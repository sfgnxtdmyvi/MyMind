package myMind.controller;

import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.beans.value.ObservableValue;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.IndexRange;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Paint;
import javafx.scene.shape.QuadCurve;
import lombok.Data;
import myMind.common.constants.LineColorConstants;
import myMind.common.constants.NodeConstants;
import myMind.common.history.CommandHistory;
import myMind.common.history.DeleteCommand;
import myMind.common.manager.ReferenceManager;
import myMind.common.util.CloneNodeUtil;
import myMind.common.util.FormatUtil;
import myMind.common.util.IdGenerator;
import myMind.common.util.SaveUtil;
import myMind.component.MapNode;
import myMind.component.MindMap;
import myMind.component.Subject;
import myMind.component.styledArea.StyleClassedTextArea;
import org.fxmisc.richtext.model.Paragraph;
import org.fxmisc.richtext.model.TwoDimensional;
import org.reactfx.collection.LiveList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Function;

@Data
public class SubjectController {

    private final Subject subject;
    private MapNode rootNode;
    private MapNode selectedNode;
    private CommandHistory commandHistory = new CommandHistory();

    private Runnable onSelect;

    public SubjectController() {
        subject = new Subject(0);
    }

    public SubjectController(Runnable onSelect) {
        this(new MapNode(NodeConstants.MIDDLE), IdGenerator.nextId(), onSelect);
    }

    public SubjectController(MapNode node, long id, Runnable onSelect) {
        subject = new Subject(id);
        rootNode = node;
        rootNode.setChildren2(new ArrayList<>());
        rootNode.getStyleClass().add("root-node");
        addNode(node, false);
        selectedNode = rootNode;
        selectedNode.getStyleClass().add("selected-node");
        this.onSelect = onSelect;
    }

    //———————————————————————————————————————————新增———————————————————————————————————————————

    /**
     * 没有子节点：往父节点一侧插入
     * 有子节点：往子节点一侧插入
     */
    public void insert() {
        byte pos = selectedNode.getPos() == NodeConstants.MIDDLE ? NodeConstants.RIGHT : selectedNode.getPos();
        List<MapNode> children = selectedNode.getChildren1();
        MapNode insertNode;
        // y 轴 + 高度的一半 = selectedNode 的中间，- 新增节点高度的一半 = 新增节点的 y轴
        double y = selectedNode.getLayoutY() + (selectedNode.getHeight() - NodeConstants.MIN_NODE_HEIGHT) / 2.0;
        if (children.isEmpty()) {
            if (selectedNode == rootNode) {
                return;
            }

            MapNode parentNode = selectedNode.getParentNode();
            //以选中文本作为新节点的内容
            StyleClassedTextArea selectedTextArea = selectedNode.getTextArea();
            IndexRange selection = selectedTextArea.getSelection();
            if (selection.getLength() != 0) {
                StyleClassedTextArea textArea = new StyleClassedTextArea();
                textArea.replaceText(selectedTextArea.getSelectedText());
                insertNode = new MapNode(pos, calculateChildX(parentNode, pos), y, textArea);
            } else {
                insertNode = new MapNode(pos, calculateChildX(parentNode, pos), y);
            }

            // 插入节点替代当前节点的位置
            parentNode.addChildAt(parentNode.getChildren(pos).indexOf(selectedNode), insertNode, pos);
            // 当前节点变成插入节点的子节点
            parentNode.removeChild(selectedNode, pos);
            insertNode.addChild(selectedNode, pos);
        } else {
            insertNode = new MapNode(pos, calculateChildX(selectedNode, pos), y);
            // 当前节点的子节点变成插入节点的子节点
            Iterator<MapNode> iterator = children.iterator();
            while (iterator.hasNext()) {
                MapNode node = iterator.next();
                iterator.remove();
                insertNode.addChild(node, pos);
            }
            selectedNode.addChild(insertNode, pos);
        }

        addNode(insertNode, true);
        adjustAsync(insertNode, () -> {
            adjustChildrenX(insertNode, pos, insertNode.getChildren1());
            refreshLines(pos);
            insertNode.addSizeListener();
        });
        saveLater();
    }

    public void addChild(byte pos) {
        if (selectedNode != rootNode && selectedNode.getPos() != pos) {
            return;
        }

        if (!selectedNode.getChildren(pos).isEmpty()) {
            setSubjectTranslateY(NodeConstants.TRANSLATE);
        }

        MapNode childNode = new MapNode(pos, calculateChildX(selectedNode, pos), 0);
        selectedNode.addChild(childNode, pos);
        addNode(childNode, true);

        adjustAsync(childNode, () -> {
            adjustChildrenY(pos);
            refreshLines(pos);
            childNode.addSizeListener();
        });
        saveLater();
    }

    public void addSibling() {
        if (selectedNode == rootNode) {
            return;
        }

        MapNode parentNode = selectedNode.getParentNode();
        MapNode siblingNode;
        byte pos = selectedNode.getPos();
        if (pos == NodeConstants.RIGHT) {
            siblingNode = new MapNode(pos, selectedNode.getLayoutX(), 0);
        } else {
            // 父节点 X 轴 - 节点间隔 - 节点最小宽度
            siblingNode = new MapNode(pos, calculateChildX(parentNode, pos), 0);
        }

        parentNode.addChildAt(parentNode.getChildren(pos).indexOf(selectedNode) + 1, siblingNode, pos);
        addNode(siblingNode, true);
        adjustAsync(siblingNode, () -> {
            adjustChildrenY(pos);
            refreshLines(pos);
            siblingNode.addSizeListener();
            setSubjectTranslateY(NodeConstants.TRANSLATE);
        });
        saveLater();
    }

    public void addNode(MapNode node, boolean needSelecting) {
        subject.addNode(node);
        setOnAction(node);
        if (needSelecting) {
            setSelectedNode(node, true);
        }
    }

    public void setOnAction(MapNode node) {
        node.setOnAction(event -> {
            byte pos = node.getPos();
            switch (event) {
                case CLICK -> {
                    setSelectedNode(node, true);
                    if (ReferenceManager.isReferencing()) {
                        ReferenceManager.setReferencing(false);

                        // 添加引用
                        MapNode srcNode = ReferenceManager.getSrcNode();
                        srcNode.setOutgoingReference(node);
                        StyleClassedTextArea textArea = srcNode.getTextArea();
                        textArea.setStyle(0, textArea.getText().length(), Collections.singletonList("quote"));

                        node.addIncomingReference(srcNode);
                        node.setSubjectId(subject.getSubjectId());
                        saveLater();
                    } else {
                        MapNode cloneNode = CloneNodeUtil.getCloneNode();
                        if (cloneNode != null) {
                            pasteSibling(cloneNode, pos);
                        }
                    }
                }
                case JUMP -> {
                    if (node.getOutgoingReference() != null) {
                        setSelectedNode(node, true);
                        MapNode targetNode = node.getOutgoingReference();
                        // 不延迟会有 bug，node 的 textArea 会获得两次焦点
                        // node 获取（因为点击） -> node 失去（targetNode 获取）->
                        // targetNode 获取（跳转） -> targetNode 失去（node 再次获取） -> node 再次获取（未知 bug）
                        Platform.runLater(() -> getMindMap().jump(targetNode.getSubjectId(), targetNode));
                    }
                }

                // 根节点有两个按钮
                case ADD_BUTTON_R -> {
                    setSelectedNode(node, true);
                    if (node.getAddButtonR().getText().equals(NodeConstants.EXPAND_R)) {
                        node.getAddButtonR().setText(NodeConstants.ADD);
                        expand();
                        adjustChildrenY(NodeConstants.RIGHT);
                        refreshLines(NodeConstants.RIGHT);
                    } else {
                        MapNode cloneNode = CloneNodeUtil.getCloneNode();
                        if (cloneNode == null) {
                            addChild(NodeConstants.RIGHT);
                        } else {
                            pasteChild(cloneNode, NodeConstants.RIGHT);
                        }
                    }
                }
                case ADD_BUTTON_L -> {
                    setSelectedNode(node, true);
                    if (node.getAddButtonL().getText().equals(NodeConstants.EXPAND_L)) {
                        node.getAddButtonL().setText(NodeConstants.ADD);
                        expand();
                        adjustChildrenY(NodeConstants.LEFT);
                        refreshLines(NodeConstants.LEFT);
                    } else {
                        MapNode cloneNode = CloneNodeUtil.getCloneNode();
                        if (cloneNode == null) {
                            addChild(NodeConstants.LEFT);
                        } else {
                            pasteChild(cloneNode, NodeConstants.LEFT);
                        }
                    }
                }

                case ADJUST_X -> {
                    adjustChildrenX(node, pos, node.getChildren(pos));
                    refreshLines(pos);
                }
                case ADJUST_Y -> {
                    if (pos == NodeConstants.MIDDLE) {
                        adjustChildrenY();
                        refreshLines();
                    } else {
                        adjustChildrenY(pos);
                        refreshLines(pos);
                    }
                }

                case CHANGE -> saveLater();
            }
        });

        node.setSetSubjectTranslateY(this::setSubjectTranslateY);
        node.setSetSubjectTranslateX(this::setSubjectTranslateX);
    }

    public void setOnActionChildren(List<MapNode> children) {
        for (MapNode node : children) {
            setOnAction(node);
            setOnActionChildren(node.getChildren1());
        }
    }

    private double calculateChildX(MapNode parentNode, byte pos) {
        if (pos == NodeConstants.LEFT) {
            // 父节点 X 轴 - 节点间隔 - 节点最小宽度
            return parentNode.getLayoutX() - NodeConstants.ADD_LEFT_NODE_GAP_X;
        } else {
            // 父节点 X 轴 + 父节点宽度 + 节点间隔
            return parentNode.getLayoutX() + parentNode.getWidth() + NodeConstants.GAP_X;
        }
    }

    //———————————————————————————————————————————复制粘贴———————————————————————————————————————————
    public void copy() {
        CloneNodeUtil.setCloneNode(selectedNode.clone());
    }

    public void cut() {
        // 根节点改成复制
        if (selectedNode == rootNode) {
            copy();
            return;
        }

        CloneNodeUtil.setCloneNode(selectedNode);

        byte pos = selectedNode.getPos();
        subject.remove(selectedNode.getChildren1());
        deleteNode(selectedNode, pos);

        adjustChildrenY(pos);
        refreshLines(pos);
        setSubjectTranslateY(selectedNode.getNodeHeight() * NodeConstants.TRANSLATE_RATE);
        adjustTranslateY(selectedNode);
        saveLater();
    }

    private void pasteChild(MapNode cloneNode, byte pos) {
        paste(selectedNode, cloneNode, -1, pos);
    }

    /**
     * 粘贴到选中节点的上面
     */
    public void pasteSibling(MapNode cloneNode, byte pos) {
        // 不放回去会丢失 cloneNode
        if (selectedNode == rootNode) {
            CloneNodeUtil.setCloneNode(cloneNode);
            return;
        }
        MapNode parentNode = selectedNode.getParentNode();
        paste(parentNode, cloneNode, parentNode.getChildren(pos).indexOf(selectedNode), pos);
    }

    /**
     * @param index -1 表示添加到最后
     * @param pos   粘到目标的左边还是右边
     */
    private void paste(MapNode parentNode, MapNode cloneNode, int index, byte pos) {
        // selectedNode 与 cloneNode 的 pos 不一致时，需要移动
        if (cloneNode.getPos() != pos) {
            cloneNode.setParentNode(parentNode);
            cloneNode.transPos(pos);
        }
        parentNode.addChildAt(index, cloneNode, pos);

        // 添加事件应在粘贴时，在复制事添加事件是用当前主题添加的，如果粘贴到其他主题则无法使用
        setOnAction(cloneNode);
        setOnActionChildren(cloneNode.getChildren1());
        subject.addClone(cloneNode);
        setSelectedNode(cloneNode, true);

        // 如果有节点引用 cloneNode，更新 subjectId
        if (cloneNode.getSubjectId() != 0) {
            cloneNode.setSubjectId(subject.getSubjectId());
        }

        adjustChildrenXY(parentNode, pos);
        if (parentNode.getChildren(pos).size() != 1) {
            double translateY = (cloneNode.getNodeHeight() + NodeConstants.GAP_Y) * NodeConstants.TRANSLATE_RATE;
            if (index != -1) {
                setSubjectTranslateY(translateY);
            } else {
                setSubjectTranslateY(-translateY);
            }
        }
        saveLater();
    }

    //———————————————————————————————————————————删除———————————————————————————————————————————

    /**
     * @param keepChildren true： 删除选中节点及其子节点
     *                     false：删除选中节点，子节点成为父节点的子节点
     */
    public void deleteNode(boolean keepChildren) {
        if (selectedNode == rootNode) {
            return;
        }
        commandHistory.execute(new DeleteCommand(this, selectedNode, keepChildren));
    }

    /**
     * 删除空白节点
     */
    public void deleteEmpty() {
        byte pos = selectedNode.getPos();
        deleteEmpty(selectedNode.getChildren1());
        adjustChildrenY(pos);
        refreshLines(pos);

        // 中间节点要删左右子节点
        if (pos == NodeConstants.MIDDLE) {
            deleteEmpty(selectedNode.getChildren2());
            adjustChildrenY(NodeConstants.LEFT);
            refreshLines(NodeConstants.LEFT);
        }
        saveLater();
    }

    private void deleteEmpty(List<MapNode> children) {
        Iterator<MapNode> iterator = children.iterator();
        while (iterator.hasNext()) {
            MapNode childNode = iterator.next();
            if (childNode.getTextArea().getText().isEmpty() && childNode.getImageName() == null) {
                iterator.remove();
                childNode.setParentNode(null);
                subject.remove(childNode);
                subject.remove(childNode.getChildren1());
                setSubjectTranslateY(childNode.getNodeHeight() * NodeConstants.TRANSLATE_RATE);
            } else {
                // 非空时，递归看子节点是否为空
                deleteEmpty(children);
            }
        }
    }

    /**
     * 删除节点
     */
    public void deleteNode(MapNode deletedNode, byte pos) {
        MapNode parentNode = deletedNode.getParentNode();
        List<MapNode> children = parentNode.getChildren(pos);
        // 有下一个节点就改成下一个节点，没有就改成上一个
        // 没有兄弟节点，就改成父节点
        if (children.size() == 1) {
            setSelectedNode(parentNode, true);
        } else {
            int index = children.indexOf(deletedNode);
            if (index != children.size() - 1) {
                setSelectedNode(children.get(index + 1), true);
            } else {
                setSelectedNode(children.get(index - 1), true);
            }
        }

        parentNode.removeChild(deletedNode, pos);
        subject.remove(deletedNode);
    }

    //———————————————————————————————————————————收起、展开———————————————————————————————————————————

    public void collapse() {
        byte pos = selectedNode.getPos();
        if (pos == NodeConstants.RIGHT) {
            selectedNode.setAddButtonText(NodeConstants.EXPAND_R);
        } else {
            selectedNode.setAddButtonText(NodeConstants.EXPAND_L);
        }
        collapse(selectedNode.getChildren1());

        if (selectedNode == rootNode) {
            selectedNode.getAddButtonR().setText(NodeConstants.EXPAND_R);
            collapse(selectedNode.getChildren2());
            adjustChildrenY(NodeConstants.LEFT);
            refreshLines(NodeConstants.LEFT);
        }

        adjustChildrenY(pos);
        refreshLines(pos);
    }

    private void collapse(List<MapNode> children) {
        for (MapNode childNode : children) {
            childNode.setVisible(false);
            collapse(childNode.getChildren1());
        }
    }

    public void expand() {
        byte pos = selectedNode.getPos();
        selectedNode.setAddButtonText(NodeConstants.ADD);
        expand(selectedNode.getChildren1());

        if (selectedNode == rootNode) {
            selectedNode.getAddButtonR().setText(NodeConstants.ADD);
            expand(selectedNode.getChildren2());
            adjustChildrenY(NodeConstants.LEFT);
            refreshLines(NodeConstants.LEFT);
        }

        adjustChildrenY(pos);
        refreshLines(pos);
    }

    private void expand(List<MapNode> children) {
        for (MapNode childNode : children) {
            childNode.setVisible(true);
            expand(childNode.getChildren1());
        }
    }

    /**
     * 收起叶子节点
     */
    public void collapseLeaf() {
        collapseLeaf(rootNode, NodeConstants.EXPAND_R, rootNode.getChildren1());
        collapseLeaf(rootNode, NodeConstants.EXPAND_L, rootNode.getChildren2());

        toCenter(rootNode);
        adjustChildrenY();
        refreshLines();
    }

    private void collapseLeaf(MapNode parentNode, String text, List<MapNode> children) {
        for (MapNode childNode : children) {
            if (childNode.getChildren1().isEmpty()) {
                parentNode.setAddButtonText(text);
                childNode.setVisible(false);
            } else {
                collapseLeaf(childNode, text, childNode.getChildren1());
            }
        }
    }

    public void expandLeaf() {
        rootNode.getAddButtonR().setText(NodeConstants.ADD);
        for (Node node : subject.getNodesLayer().getChildren()) {
            MapNode mapNode = (MapNode) node;
            mapNode.setAddButtonText(NodeConstants.ADD);
            mapNode.setVisible(true);
        }

        toCenter(rootNode);
        adjustChildrenY();
        refreshLines();
    }

    //—————————————————————————————————————————文本处理—————————————————————————————————————————

    /**
     * 格式化
     */
    public void format() {
        StyleClassedTextArea textArea = selectedNode.getTextArea();
        IndexRange selection = textArea.getSelection();
        // 没有选中文本则格式化全部，否则只格式化选中的文本
        if (selection.getLength() == 0) {
            textArea.selectAll();
            String selectedText = textArea.getSelectedText();
            textArea.replaceText(FormatUtil.format(selectedText));
        } else {
            String selectedText = textArea.getSelectedText();
            String formatedText = FormatUtil.format(selectedText);
            textArea.replaceText(selection.getStart(), selection.getEnd(), formatedText);
        }
    }

    /**
     * 分割节点
     * 切割选中文本到新节点
     * 冒号左边的保留在原节点，冒号右边的移到新节点
     */
    public void split() {
        StyleClassedTextArea textArea = selectedNode.getTextArea();
        IndexRange selection = textArea.getSelection();
        String newNodeText;

        if (selection.getLength() != 0) {
            newNodeText = textArea.getSelectedText();
            textArea.replaceText(selection.getStart(), selection.getEnd(), "");
        } else {
            String[] split = FormatUtil.split(textArea.getText());
            if (split == null) {
                return;
            }
            textArea.replaceText(split[0]);
            newNodeText = split[1];
        }

        StyleClassedTextArea childTextArea = new StyleClassedTextArea();
        childTextArea.replaceText(newNodeText);
        byte pos = selectedNode.getPos();
        MapNode newNode = new MapNode(pos, calculateChildX(selectedNode, pos), 0, childTextArea);

        selectedNode.addChild(newNode, pos);
        addNode(newNode, false);
        adjustAsync(newNode, () -> {
            adjustChildrenX(selectedNode, pos, selectedNode.getChildren(pos));
            adjustChildrenY(pos);
            refreshLines(pos);
            newNode.addSizeListener();
        });
    }

    /**
     * 向下复制一行，或复制选中文本
     */
    public void copyLine() {
        StyleClassedTextArea textArea = selectedNode.getTextArea();
        int caretPos = textArea.getCaretPosition();

        IndexRange selection = textArea.getSelection();
        if (selection.getLength() == 0) {
            textArea.selectLine();
        }
        selection = textArea.getSelection();

        String selectedText = textArea.getSelectedText();
        textArea.replaceText(selection.getStart(), selection.getEnd(), selectedText + "\n" + selectedText);
        textArea.moveTo(caretPos + selectedText.length() + 1);
    }

    /**
     * 删除当前行，保持光标不变
     */
    public void deleteLine() {
        StyleClassedTextArea textArea = selectedNode.getTextArea();

        int caretPos = textArea.getCaretPosition();
        TwoDimensional.Position pos = textArea.offsetToPosition(caretPos, TwoDimensional.Bias.Forward);
        int rowIndex = pos.getMajor();
        int columnIndex = pos.getMinor();

        LiveList<Paragraph<Collection<String>, String, Collection<String>>> paragraphs = textArea.getParagraphs();
        // 当前行的起始偏移量
        int start = 0;
        for (int i = 0; i < rowIndex; i++) {
            start += paragraphs.get(i).length();
        }
        // 当前行的结束偏移量（包含换行符）
        int end = start + paragraphs.get(rowIndex).length() + 1;

        if (paragraphs.size() - 1 == rowIndex) {
            // 当前是最后一行，移动到上一行
            rowIndex = rowIndex - 1;
            // 上一行的长度小于当前列索引，将列索引设为上一行的末尾
            if (paragraphs.size() != 1 && paragraphs.get(rowIndex).length() < columnIndex) {
                columnIndex = paragraphs.get(rowIndex).length();
            }
        }
        // 下一行的长度小于当前列索引，将列索引设为下一行的末尾
        else if (paragraphs.size() != 1 && paragraphs.get(rowIndex + 1).length() < columnIndex) {
            columnIndex = paragraphs.get(rowIndex + 1).length();
        }

        textArea.deleteText(start, end);

        if (textArea.getLength() == 0) {
            return;
        }
        textArea.moveTo(rowIndex, columnIndex);
    }

    //———————————————————————————————————————————调整节点坐标———————————————————————————————————————————

    public void adjustXY() {
        adjustChildrenXY(rootNode, NodeConstants.RIGHT);
        adjustChildrenXY(rootNode, NodeConstants.LEFT);
    }

    public void adjustChildrenXY(MapNode node, byte pos) {
        adjustChildrenX(node, pos, node.getChildren(pos));
        adjustChildrenY(pos);
        refreshLines(pos);
    }

    /**
     * 调整子节点 X 坐标
     */
    public void adjustChildrenX(MapNode parentNode, byte pos, List<MapNode> children) {
        if (children.isEmpty()) {
            return;
        }

        if (pos == NodeConstants.LEFT) {
            // 父节点的 X 坐标 - 节点间隔 - 子节点的宽度
            double childX = parentNode.getLayoutX() - NodeConstants.GAP_X;
            for (MapNode child : children) {
                child.setLayoutX(childX - child.getWidth());
                adjustChildrenX(child, pos, child.getChildren1());
            }
        } else {
            // 父节点的 X 坐标 + 父节点的宽度 + 节点间隔
            double childX = calculateChildX(parentNode, pos);
            for (MapNode child : children) {
                child.setLayoutX(childX);
                adjustChildrenX(child, pos, child.getChildren1());
            }
        }
    }

    public void adjustChildrenY() {
        adjustChildrenY(NodeConstants.RIGHT);
        adjustChildrenY(NodeConstants.LEFT);
    }

    // 调整子节点Y坐标
    public void adjustChildrenY(byte pos) {
        adjustChildrenY(rootNode, null, rootNode.getChildren(pos));
    }

    /**
     * 子节点以父节点为中心，依次排列
     */
    private void adjustChildrenY(MapNode parentNode, Double y, List<MapNode> children) {
        if (children.isEmpty()) {
            return;
        }

        // 递归时，y 不为空，以传入的 y 为第一个子节点的 Y 坐标
        double childY;
        if (y == null) {
            double totalHeight = parentNode.getChildrenHeight(children);
            double parentMidY = parentNode.getLayoutY() + parentNode.getHeight() / 2.0;
            childY = parentMidY - totalHeight / 2.0;
        } else {
            childY = y;
        }

        for (MapNode childNode : children) {
            if (!childNode.isVisible()) {
                continue;
            }

            List<MapNode> childrenOfChild = childNode.getChildren1();
            double selfHeight = childNode.getHeight();
            if (childrenOfChild.isEmpty()) {
                childNode.setLayoutY(childY);
                // 当前Y + 当前节点高度 + 间距
                childY += selfHeight + NodeConstants.GAP_Y;
            } else {
                // 当前节点的高度 < 子节点的总高度
                if (selfHeight < childNode.getChildrenHeight(childrenOfChild)) {
                    // 先调整子节点们的位置，再让当前节点在子节点的中间
                    adjustChildrenY(childNode, childY, childrenOfChild);
                    double lastY = childNode.getLastY();
                    childNode.setLayoutY((childNode.getFirstY() + lastY - selfHeight) / 2.0);
                    // 最后一个子节点的底部 + 间距
                    childY = lastY + NodeConstants.GAP_Y;
                } else {
                    childNode.setLayoutY(childY);
                    // 当前 Y + 当前节点高度 + 间距
                    childY += selfHeight + NodeConstants.GAP_Y;
                    adjustChildrenY(childNode, null, childrenOfChild);
                }
            }
        }
    }

    /**
     * 在 node 得到真正的高度后，进行调整，并添加尺寸监听
     */
    public void adjustAsync(MapNode node, final Runnable runnable) {
        ChangeListener<Number> changeListener = new ChangeListener<>() {
            @Override
            public void changed(ObservableValue<? extends Number> obs, Number oldVal, Number newVal) {
                obs.removeListener(this);
                runnable.run();
            }
        };
        node.heightProperty().addListener(changeListener);
    }

    //———————————————————————————————————————————调整 subject 的位置———————————————————————————————————————————

    /**
     * 调整节点与 scene 下面和上面的间距
     */
    public void adjustTranslateY(MapNode mapNode) {
        // 定位到 tabHeaderArea 下面的位置
        MindMap mindMap = getMindMap();
        StackPane tabHeaderArea = (StackPane) mindMap.lookup(".tab-header-area");
        Point2D mindMapPoint = mindMap.localToScene(0, tabHeaderArea.getHeight());

        Point2D sceneCoords = mapNode.localToScene(0, 0);
        double mapNodeY = sceneCoords.getY();
        if (mapNodeY < mindMapPoint.getY()) {
            setSubjectTranslateY(mindMapPoint.getY() - mapNodeY);
        } else if (mapNode.getScene().getHeight() < mapNodeY + mapNode.getHeight()) {
            double dy = mapNode.getScene().getHeight() - mapNodeY + mapNode.getHeight();
            setSubjectTranslateY(dy);
        }
    }

    public void adjustTranslateX(MapNode mapNode) {
        Point2D sceneCoords = mapNode.localToScene(0, 0);
        double mapNodeX = sceneCoords.getX();
        if (mapNodeX < 0) {
            setSubjectTranslateX(-mapNodeX);
        } else if (mapNode.getScene().getWidth() < mapNodeX + mapNode.getWidth()) {
            double dx = mapNode.getScene().getWidth() - mapNodeX + mapNode.getWidth();
            setSubjectTranslateX(dx);
        }
    }

    public void toCenter(MapNode mapNode) {
        Point2D sceneCoords = mapNode.localToScene(0, 0);
        double mapNodeX = sceneCoords.getX();
        double mapNodeY = sceneCoords.getY();

        MindMap mindMap = getMindMap();
        StackPane tabHeaderArea = (StackPane) mindMap.lookup(".tab-header-area");
        double mindMapHeight = mapNode.getScene().getHeight() - tabHeaderArea.getHeight();
        double centerX = (mapNode.getScene().getWidth() - mapNode.getWidth()) / 2;
        double centerY = (mindMapHeight - mapNode.getHeight()) / 2;

        setSubjectTranslateX(centerX - mapNodeX);
        setSubjectTranslateY(centerY - mapNodeY);
    }

    public void setSubjectTranslateY(double translateY) {
        subject.setTranslateY(subject.getTranslateY() + translateY);
    }

    public void setSubjectTranslateX(double translateX) {
        subject.setTranslateX(subject.getTranslateX() + translateX);
    }

    //———————————————————————————————————————————刷新连线———————————————————————————————————————————

    public void refreshLines() {
        refreshLines(NodeConstants.RIGHT);
        refreshLines(NodeConstants.LEFT);
    }

    public void refreshLines(byte pos) {
        subject.clearLine(pos);
        // 根节点的子结点：颜色根据索引从 LineColorConstants 获取
        refreshLines(rootNode, LineColorConstants::getColor, rootNode.getChildren(pos));
    }

    private void refreshLines(MapNode parentNode, Function<Integer, Paint> paintSupplier, List<MapNode> children) {
        int size = children.size();
        if (size == 0) {
            return;
        }

        double parentMidY = parentNode.getMidY();
        for (int i = 0; i < size; i++) {
            MapNode childNode = children.get(i);
            // 收起的节点不绘制
            if (!childNode.isVisible()) {
                continue;
            }

            Paint color = paintSupplier.apply(i);
            double childMidY = childNode.getMidY();
            byte pos = childNode.getPos();
            QuadCurve curve = getQuadCurve(
                    // 线的起点由子节点的方位决定，避免根节点的左子节点的线在相反方向
                    parentNode.getStartX(getOffset(Math.abs(childMidY - parentMidY)), pos), parentMidY,
                    childNode.getEndX(), childMidY,
                    color
            );
            subject.addLine(curve, pos);

            // 非根节点的子结点：使用同一个颜色
            refreshLines(childNode, _ -> color, childNode.getChildren1());
        }
    }

    /**
     * @param level 子节点离父节点 y 轴的距离
     * @return 线往父节点 x 轴深入的距离
     */
    private double getOffset(double level) {
        if (level >= 300) return 30;
        return (level / 10);
    }

    private QuadCurve getQuadCurve(double startX, double startY, double endX, double endY, Paint paint) {
        QuadCurve curve = new QuadCurve(
                startX, startY,
                startX, endY,
                endX, endY
        );
        curve.setStroke(paint);
        curve.setStrokeWidth(2.8);
        curve.setFill(null);
        return curve;
    }

    //—————————————————————————————————————————切换选中节点—————————————————————————————————————————

    public void setSelectedNode(MapNode node, boolean needRecording) {
        // 保证文本框在任何情况下都能获得焦点
        node.getTextArea().requestFocus();
        if (selectedNode == node) {
            return;
        }
        selectedNode.getStyleClass().remove("selected-node");
        selectedNode = node;
        selectedNode.getStyleClass().add("selected-node");
        if (needRecording) {
            onSelect.run();
        }
    }

    public void moveRight() {
        // 左边节点 -> 父节点
        // 根、右边节点 -> 中间的右子节点
        move(NodeConstants.LEFT, NodeConstants.RIGHT);
    }

    public void moveLeft() {
        // 父节点 <- 右边节点
        // 中间的左子节点 <- 左边、根节点
        move(NodeConstants.RIGHT, NodeConstants.LEFT);
    }

    private void move(byte pos, byte tarDir) {
        if (selectedNode.getPos() == pos) {
            setSelectedNode(selectedNode.getParentNode(), true);
            adjustTranslateX(selectedNode);
        } else {
            List<MapNode> children = selectedNode.getChildren(tarDir);
            if (!children.isEmpty()) {
                setSelectedNode(children.get(children.size() / 2), true);
                adjustTranslateX(selectedNode);
            }
        }
    }

    public void moveUp() {
        move(-1);
    }

    public void moveDown() {
        move(1);
    }

    private void move(int dir) {
        if (selectedNode == rootNode) {
            return;
        }

        byte pos = selectedNode.getPos();
        MapNode parentNode = selectedNode.getParentNode();
        List<MapNode> children = parentNode.getChildren(pos);
        int index = children.indexOf(selectedNode);
        // 边界索引：上移看第一个，下移看最后一个
        int boundaryIndex = (dir == -1) ? 0 : children.size() - 1;

        if (index != boundaryIndex) {
            // 有相邻兄弟，直接选中
            setSelectedNode(children.get(index + dir), true);
        } else {
            // 没有相邻兄弟，需要跨层找“祖先的兄弟”
            int depth = 1;
            MapNode ancestor = parentNode;
            if (ancestor == rootNode) {
                return;
            }
            // 祖先和祖先的兄弟的共同祖先
            MapNode commoAncestor = ancestor.getParentNode();
            List<MapNode> childrenOfAncestor = commoAncestor.getChildren(pos);
            int boundary = (dir == -1) ? 0 : childrenOfAncestor.size() - 1;

            // 向上找，直到找到一个有兄弟的祖先
            while ((index = childrenOfAncestor.indexOf(ancestor)) == boundary) {
                ancestor = commoAncestor;
                commoAncestor = ancestor.getParentNode();
                if (commoAncestor == null) {
                    return;
                }
                childrenOfAncestor = commoAncestor.getChildren(pos);
                boundary = (dir == -1) ? 0 : childrenOfAncestor.size() - 1;
                depth++;
            }

            // 当前节点的兄弟，它的初值是当前节点的祖先的兄弟
            MapNode brother = childrenOfAncestor.get(index + dir);
            // 深入祖先的兄弟的子树，上移取最后一个孩子，下移取第一个孩子
            while (depth != 0) {
                List<MapNode> childrenOfBrother = brother.getChildren1();
                if (childrenOfBrother.isEmpty()) {
                    break;
                }
                int childIndex = (dir == -1) ? childrenOfBrother.size() - 1 : 0;
                brother = childrenOfBrother.get(childIndex);
                depth--;
            }
            setSelectedNode(brother, true);
        }
        adjustTranslateY(selectedNode);
    }

    //—————————————————————————————————————————移动节点—————————————————————————————————————————

    public void moveNodeUp() {
        moveNode(-1);
    }

    public void moveNodeDown() {
        moveNode(1);
    }

    private void moveNode(int dir) {
        if (selectedNode == rootNode) {
            return;
        }

        byte pos = selectedNode.getPos();
        MapNode parentNode = selectedNode.getParentNode();
        List<MapNode> children = parentNode.getChildren(pos);
        int index = children.indexOf(selectedNode);
        int targetIndex = index + dir;
        if (targetIndex < 0 || targetIndex >= children.size()) {
            return;
        }

        children.remove(index);
        children.add(targetIndex, selectedNode);

        adjustChildrenY(parentNode, null, children);
        refreshLines(pos);
        saveLater();
    }

    //———————————————————————————————————————————其他———————————————————————————————————————————

    public void undo() {
        commandHistory.undo();
        saveLater();
    }

    public void redo() {
        commandHistory.redo();
    }

    public MindMap getMindMap() {
        return (MindMap) getSubject().getParent().getParent();
    }

    public void saveLater() {
        SaveUtil.saveLater(getMindMap());
    }
}