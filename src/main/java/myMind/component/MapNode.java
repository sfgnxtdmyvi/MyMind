package myMind.component;

import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import lombok.Data;
import lombok.EqualsAndHashCode;
import myMind.common.constants.ConfigConstants;
import myMind.common.constants.NodeConstants;
import myMind.common.constants.NodeEvent;
import myMind.common.util.IOUtil;
import myMind.common.util.IdGenerator;
import myMind.common.util.MessageUtil;
import myMind.component.styledArea.StyleClassedTextArea;
import org.fxmisc.richtext.model.EditableStyledDocument;
import org.fxmisc.richtext.model.ReadOnlyStyledDocument;
import org.fxmisc.richtext.model.SimpleEditableStyledDocument;

import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;

@Data
// 从 nodesLayer 中 remove 时，要用到 equals，不能依赖可变的属性
@EqualsAndHashCode(of = "nodeId")
public class MapNode extends StackPane {

    private final long nodeId;
    private long subjectId;

    // 节点之间的关系
    private byte pos;
    private MapNode parentNode;
    // 非根节点：用 children1 存放子节点
    // 根节点：用 children1 存放右子节点，children2 存放左子节点
    private List<MapNode> children1;
    private List<MapNode> children2;
    private MapNode outgoingReference;
    private List<MapNode> incomingReferences;

    private Consumer<NodeEvent> onAction;
    private Consumer<Double> setSubjectTranslateY;
    private Consumer<Double> setSubjectTranslateX;

    private VBox contentBox;
    private StyleClassedTextArea textArea;

    private Button addButtonR;
    private Button addButtonL;

    // 图片
    private StackPane imageContainer;
    private ImageView imageView;
    private Button closeButton;
    private String imageName;
    private boolean isResizing = false;
    private double startX;
    private double startWidth;
    private double ratio;

    public MapNode(byte pos) {
        this(pos, IdGenerator.nextId(), new StyleClassedTextArea());
    }

    public MapNode(byte pos, double x, double y) {
        this(pos);
        setLayoutX(x);
        setLayoutY(y);
    }

    public MapNode(byte pos, double x, double y, StyleClassedTextArea textArea) {
        this(pos, IdGenerator.nextId(), textArea);
        setLayoutX(x);
        setLayoutY(y);
    }

    public MapNode(byte pos, long id, StyleClassedTextArea textArea) {
        this.pos = pos;
        children1 = new ArrayList<>();
        nodeId = id;

        this.textArea = textArea;
        textArea.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        contentBox = new VBox(textArea);
        contentBox.setAlignment(Pos.CENTER);
        contentBox.setPadding(new Insets(NodeConstants.PADDING));
        contentBox.setSpacing(1);
        getChildren().add(contentBox);

        // 中间节点会添加两个按钮
        if (pos != NodeConstants.LEFT) {
            addButton(NodeConstants.RIGHT);
        }
        if (pos != NodeConstants.RIGHT) {
            addButton(NodeConstants.LEFT);
        }

        getStyleClass().add("node");

        addListener();
    }

    //———————————————————————————————————————————按钮———————————————————————————————————————————

    public void setAddButtonText(String text) {
        if (pos == NodeConstants.RIGHT) {
            addButtonR.setText(text);
        } else {
            addButtonL.setText(text);
        }
    }

    public void addButton(byte pos) {
        if (pos == NodeConstants.RIGHT) {
            addButtonR = new Button(NodeConstants.ADD);
            addButtonR.getStyleClass().addAll("add-button", "add-button-r");
            addButtonR.setVisible(false);
            StackPane.setAlignment(addButtonR, Pos.CENTER_RIGHT);
            getChildren().add(addButtonR);
        } else {
            addButtonL = new Button(NodeConstants.ADD);
            addButtonL.getStyleClass().addAll("add-button", "add-button-l");
            addButtonL.setVisible(false);
            StackPane.setAlignment(addButtonL, Pos.CENTER_LEFT);
            getChildren().add(addButtonL);
        }
    }

    public void removeButton(byte pos) {
        if (pos == NodeConstants.RIGHT) {
            getChildren().remove(addButtonR);
            addButtonR.setOnAction(null);
            addButtonR = null;
        } else {
            getChildren().remove(addButtonL);
            addButtonL.setOnAction(null);
            addButtonL = null;
        }
    }

    /**
     * 移动按钮
     */
    public void transBtn(byte pos) {
        if (pos == NodeConstants.RIGHT) {
            removeButton(NodeConstants.LEFT);
        } else {
            removeButton(NodeConstants.RIGHT);
        }
        addButton(pos);
        addButtonListen(pos);
    }

    //———————————————————————————————————————————图片———————————————————————————————————————————

    public void setImage(String imageName, double imageWidth, double imageHeight) {
        buildImageContainer();
        imageView.setImage(new Image(new File(ConfigConstants.DIR_IMAGES + imageName).toURI().toString()));
        imageView.setFitWidth(imageWidth);
        imageView.setFitHeight(imageHeight);
        ratio = imageWidth / imageHeight;
        this.imageName = imageName;
    }

    private void buildImageContainer() {
        imageView = new ImageView();
        imageView.setSmooth(true);

        closeButton = new Button(NodeConstants.CLOSE);
        closeButton.getStyleClass().add("close-button");
        closeButton.setVisible(false);
        StackPane.setAlignment(closeButton, Pos.TOP_RIGHT);

        // StackPane 负责显示边框
        // 只有 Region 及其子类才能通过 CSS 设置边框和背景
        imageContainer = new StackPane(imageView, closeButton);
        // 在一个会拉伸子节点的布局容器中，如果子节点没有设置最大尺寸限制，它会填满可用空间
        imageContainer.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        addImageListener();
        contentBox.getChildren().addFirst(imageContainer);
    }

    //———————————————————————————————————————————监听器———————————————————————————————————————————

    private void addListener() {
        // 由于 addButton 是一个独立的 Button 组件，它会消费鼠标事件，事件不会冒泡到父节点 MapNode，
        // 需要在 addButton 的事件处理逻辑中添加 setSelectedNode(model)
        // 如果在选中文本时，拖到节点外面，不会触发点击事件，因为“按下”一个节点后，拖到到其他地方再“释放”，不会触发 MOUSE_CLICKED
        // MOUSE_PRESSED 保证在按下时，就切换选中节点
        contentBox.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> {
            if (event.getButton() != MouseButton.PRIMARY && event.getButton() != MouseButton.SECONDARY) {
                return;
            }
            if (event.isShortcutDown()) {
                onAction.accept(NodeEvent.JUMP);
            } else {
                // 让光标定位先执行，避免样式切换导致后续算出来的字符索引比实际点击位置靠后
                Platform.runLater(() -> onAction.accept(NodeEvent.CLICK));
            }
        });

        addButtonListen();

        // 粘贴图片
        setOnKeyReleased(event -> {
            if (event.isControlDown() && event.getCode() == KeyCode.V) {
                // javafx 的剪贴板获取不了图片，只能用 awt 的
                Transferable transferable = Toolkit.getDefaultToolkit().getSystemClipboard().getContents(null);
                if (transferable != null && transferable.isDataFlavorSupported(DataFlavor.imageFlavor)) {
                    try {
                        BufferedImage bufferedImage = (BufferedImage) transferable.getTransferData(DataFlavor.imageFlavor);
                        Image clipboardImage = SwingFXUtils.toFXImage(bufferedImage, null);

                        if (imageContainer == null) {
                            buildImageContainer();
                        }
                        imageView.setImage(clipboardImage);
                        double imageWidth = clipboardImage.getWidth();
                        double imageHeight = clipboardImage.getHeight();
                        //如果开启了 150% 缩放
                        //截图时，系统记录的是逻辑像素，比如 100x100，按 150% 缩放渲染出来是 150x150
                        //但 awt 剪贴板拿到的是物理像素，就是 150x150，再按 150% 缩放渲染出来是 225x225
                        imageView.setFitWidth(imageWidth / ConfigConstants.SCALE);
                        imageView.setFitHeight(imageHeight / ConfigConstants.SCALE);
                        ratio = imageWidth / imageHeight;
                        imageName = IOUtil.saveImage(bufferedImage, imageName);
                        onAction.accept(NodeEvent.CHANGE);
                    } catch (UnsupportedFlavorException | IOException ex) {
                        MessageUtil.showMessage("粘贴失败：" + ex.getMessage());
                    }
                }

                event.consume();
            }
        });

        textArea.textProperty().addListener(
                (_, _, _) -> onAction.accept(NodeEvent.CHANGE));

        textArea.focusedProperty().addListener((_, _, newVal) -> {
            if (!newVal) {
                // 清除选区，恢复背景色
                textArea.deselect();
                if (textArea.getText().isEmpty() && imageName != null) {
                    textArea.setVisible(false);
                }
            }
        });
    }

    /**
     * 按钮监听
     */
    private void addButtonListen() {
        // 鼠标移入左右中心点时，显示添加按钮
        if (pos == NodeConstants.MIDDLE) {
            setOnMouseMoved(e -> {
                double midHeight = getBoundsInLocal().getHeight() / 2;
                double y = e.getY();

                if (getBoundsInLocal().getWidth() - NodeConstants.BUTTON_THRESHOLD < e.getX() &&
                        midHeight - NodeConstants.BUTTON_THRESHOLD < y && y < midHeight + NodeConstants.BUTTON_THRESHOLD) {
                    addButtonR.setVisible(true);
                }
                if (e.getX() < NodeConstants.BUTTON_THRESHOLD &&
                        midHeight - NodeConstants.BUTTON_THRESHOLD < y && y < midHeight + NodeConstants.BUTTON_THRESHOLD) {
                    addButtonL.setVisible(true);
                }
            });
            setOnMouseExited(_ -> {
                addButtonR.setVisible(false);
                addButtonL.setVisible(false);
            });

            addButtonR.setOnAction(_ -> onAction.accept(NodeEvent.ADD_BUTTON_R));
            addButtonL.setOnAction(_ -> onAction.accept(NodeEvent.ADD_BUTTON_L));
        } else {
            addButtonListen(pos);
        }
    }

    public void addButtonListen(byte pos) {
        if (pos == NodeConstants.RIGHT) {
            setOnMouseMoved(e -> {
                double midHeight = getBoundsInLocal().getHeight() / 2;
                double y = e.getY();
                if (getBoundsInLocal().getWidth() - NodeConstants.BUTTON_THRESHOLD < e.getX() &&
                        midHeight - NodeConstants.BUTTON_THRESHOLD < y && y < midHeight + NodeConstants.BUTTON_THRESHOLD) {
                    addButtonR.setVisible(true);
                }
            });
            setOnMouseExited(_ -> addButtonR.setVisible(false));

            addButtonR.setOnAction(_ -> onAction.accept(NodeEvent.ADD_BUTTON_R));
        } else {
            setOnMouseMoved(e -> {
                double midHeight = getBoundsInLocal().getHeight() / 2;
                double y = e.getY();
                if (e.getX() < NodeConstants.BUTTON_THRESHOLD &&
                        midHeight - NodeConstants.BUTTON_THRESHOLD < y && y < midHeight + NodeConstants.BUTTON_THRESHOLD) {
                    addButtonL.setVisible(true);
                }
            });
            setOnMouseExited(_ -> addButtonL.setVisible(false));

            addButtonL.setOnAction(_ -> onAction.accept(NodeEvent.ADD_BUTTON_L));
        }
    }

    private void addImageListener() {
        // 鼠标移入时，显示边框
        imageContainer.setOnMouseEntered(_ -> imageContainer.getStyleClass().add("nodeImage"));

        imageContainer.setOnMouseExited(_ -> {
            if (!isResizing) {
                imageContainer.getStyleClass().remove("nodeImage");
                closeButton.setVisible(false);
            }
        });

        // 鼠标悬浮在右下角显示缩放图标，在右上角显示关闭图标
        imageContainer.setOnMouseMoved(e -> {
            double imageWidth = imageView.getBoundsInLocal().getWidth();
            double imageHeight = imageView.getBoundsInLocal().getHeight();

            // 不能合并两个 x 轴的判断，当在右下角出现了缩放图标后，往上移动，x 轴不变时，会进入 x 轴的分支，导致缩放图标不恢复
            if (imageWidth - NodeConstants.RESIZE_THRESHOLD < e.getX() && imageHeight - NodeConstants.RESIZE_THRESHOLD < e.getY()) {
                imageContainer.setCursor(Cursor.SE_RESIZE);
            } else if (imageWidth - NodeConstants.RESIZE_THRESHOLD < e.getX() && e.getY() < NodeConstants.BUTTON_THRESHOLD) {
                imageContainer.setCursor(Cursor.HAND);
                closeButton.setVisible(true);
            } else {
                imageContainer.setCursor(Cursor.DEFAULT);
            }
        });

        closeButton.setOnAction(_ -> {
            imageView.setImage(null);
            imageContainer.setVisible(false);
            imageContainer.setManaged(false);
            IOUtil.deleteImage(imageName);
            imageName = null;
            textArea.setVisible(true);
            onAction.accept(NodeEvent.CHANGE);
        });

        // 缩放
        imageContainer.setOnMousePressed(e -> {
            startX = e.getSceneX();
            startWidth = imageView.getFitWidth();

            if (imageView.getBoundsInLocal().getWidth() - NodeConstants.RESIZE_THRESHOLD < e.getX()
                    && imageView.getBoundsInLocal().getHeight() - NodeConstants.RESIZE_THRESHOLD < e.getY()) {
                isResizing = true;
                imageView.setCursor(Cursor.SE_RESIZE);
            }
        });

        imageContainer.setOnMouseDragged(e -> {
            if (isResizing) {
                double imageWidth = startWidth + e.getSceneX() - startX;
                imageView.setFitWidth(imageWidth);
                // 根据宽度的变化量，按宽高比计算高度
                imageView.setFitHeight(imageWidth / ratio);
            }
        });

        imageContainer.setOnMouseReleased(_ -> {
            if (isResizing) {
                isResizing = false;
                imageView.setCursor(Cursor.DEFAULT);
            }
            // 点击有图片没有文字的节点显示 textArea
            else if (!textArea.isVisible()) {
                textArea.setVisible(true);
                textArea.requestFocus();
            }
        });
    }

    public void addSizeListener() {
        heightProperty().addListener((_, oldVal, newVal) -> {
            setSubjectTranslateY.accept((oldVal.doubleValue() - newVal.doubleValue()) * NodeConstants.TRANSLATE_RATE);
            onAction.accept(NodeEvent.ADJUST_Y);
        });

        widthProperty().addListener((_, oldVal, newVal) -> {
            double newWidth = newVal.doubleValue();
            if (pos == NodeConstants.LEFT) {
                setLayoutX(getLayoutX() + oldVal.doubleValue() - newWidth);
            }

            Point2D nodeCoords = localToScene(0, 0);
            double nodeMinX = nodeCoords.getX();
            // 与 mindMap 左边的距离
            if (nodeMinX < NodeConstants.SELECTED_NODE_BORDER_WIDTH) {
                setSubjectTranslateX.accept(NodeConstants.SELECTED_NODE_BORDER_WIDTH - nodeMinX);
            } else {
                double mindMapMaxX = getScene().getWidth() - NodeConstants.SELECTED_NODE_BORDER_WIDTH;
                double nodeMaxX = nodeMinX + newWidth;
                if (mindMapMaxX < nodeMaxX) {
                    setSubjectTranslateX.accept(mindMapMaxX - nodeMaxX);
                }
            }
            onAction.accept(NodeEvent.ADJUST_X);
        });
    }

    //—————————————————————————————————————————增—————————————————————————————————————————

    public void addChild(MapNode child, byte pos) {
        addChildAt(-1, child, pos);
    }

    public void addChildAt(int index, MapNode child, byte pos) {
        List<MapNode> children = getChildren(pos);
        if (index == -1) {
            children.add(child);
        } else {
            children.add(index, child);
        }
        child.setParentNode(this);
    }

    //—————————————————————————————————————————删—————————————————————————————————————————

    public void removeChild(MapNode child, byte pos) {
        removeChild(child, null, pos);
    }

    public void removeChild(MapNode child, MapNode parentNode, byte pos) {
        getChildren(pos).remove(child);
        child.setParentNode(parentNode);
    }

    //———————————————————————————————————————————尺寸———————————————————————————————————————————

    @Override
    protected double computePrefWidth(double height) {
        double width = super.computePrefWidth(height);
        return Math.max(width, NodeConstants.MIN_NODE_WIDTH);
    }

    @Override
    protected double computePrefHeight(double width) {
        double height = super.computePrefHeight(width);
        return Math.max(height, NodeConstants.MIN_NODE_HEIGHT);
    }

    //———————————————————————————————————————————高度———————————————————————————————————————————

    /**
     * 子节点的总高度
     * 所有子节点的高度 + 间隔
     */
    public double getChildrenHeight(List<MapNode> children) {
        double totalHeight = 0;
        int size = 0;
        for (MapNode child : children) {
            if (child.isVisible()) {
                totalHeight += child.getNodeHeight();
                size++;
            }
        }
        totalHeight += size != 0 ? NodeConstants.GAP_Y * (size - 1) : 0;
        return totalHeight;
    }

    /**
     * 节点的高度
     * Math.max（当前节点的高度，子节点的总高度）
     */
    public double getNodeHeight() {
        // 每个调用的地方都可见，不用判断 isVisible
        if (children1.isEmpty()) {
            return getHeight();
        }
        return Math.max(getHeight(), getChildrenHeight(children1));
    }

    public void setRegionHeight(double height) {
        setHeight(height);
    }

    //———————————————————————————————————————————位置———————————————————————————————————————————

    public double getFirstY() {
        List<MapNode> children = getChildren1();
        // 找到第一个可见的子节点
        MapNode fistNode = children.getFirst();
        for (int i = 1; i < children.size() && !fistNode.isVisible(); i++) {
            fistNode = children.get(i);
        }
        // 从 adjustChildrenY 调用这个方法时，必然有可见的子节点，
        // 递归时，可能从头找到尾都是收起的节点，返回到上层的 Math.min(selfEndY, Integer.MAX_VALUE)
        if (!fistNode.isVisible()) {
            return Integer.MAX_VALUE;
        }
        if (!fistNode.getChildren1().isEmpty()) {
            // 当前节点可能比子节节点的总高度更高
            return Math.min(fistNode.getLayoutY(), fistNode.getFirstY());
        } else {
            return fistNode.getLayoutY();
        }
    }

    public double getLastY() {
        MapNode lastNode = getLastChild();
        List<MapNode> children = getChildren1();
        for (int i = children.size() - 2; i >= 0 && !lastNode.isVisible(); i--) {
            lastNode = children.get(i);
        }
        double selfEndY = lastNode.getLayoutY() + lastNode.getHeight();
        if (!lastNode.isVisible()) {
            return Integer.MIN_VALUE;
        }
        if (!lastNode.getChildren1().isEmpty()) {
            return Math.max(selfEndY, lastNode.getLastY());
        } else {
            return selfEndY;
        }
    }

    public double getMidY() {
        return getLayoutY() + getHeight() / 2;
    }

    public double getStartX(double offset, byte pos) {

        if (pos == NodeConstants.LEFT) {
            return getLayoutX() + offset;
        } else {
            return getLayoutX() + getWidth() - offset;
        }
    }

    /**
     * 子节点中间的点
     * ———————     ———————
     * | 左节点 •   • 右节点 |
     * ———————     ———————
     */
    public double getEndX() {
        if (pos == NodeConstants.LEFT) {
            return getLayoutX() + getWidth();
        } else {
            return getLayoutX();
        }
    }

    //———————————————————————————————————————————节点———————————————————————————————————————————

    public List<MapNode> getChildren(byte pos) {
        if (this.pos == NodeConstants.MIDDLE) {
            return pos == NodeConstants.LEFT ? children2 : children1;
        } else {
            return children1;
        }
    }

    public MapNode getLastChild() {
        return children1.getLast();
    }

    @Override
    public MapNode clone() {
        // 克隆当前节点
        MapNode cloneNode = new MapNode(pos, IdGenerator.nextId(), cloneTextArea());
        if (imageName != null) {
            cloneNode.setImage(imageName, imageView.getFitWidth(), imageView.getFitHeight());
            cloneNode.getTextArea().setVisible(textArea.isVisible());
        }
        cloneNode.setWidth(getWidth());
        cloneNode.setHeight(getHeight());
        cloneNode.addSizeListener();
        // 克隆子节点
        for (MapNode childNode : getChildren1()) {
            cloneNode.addChild(childNode.clone(), pos);
        }

        if (pos == NodeConstants.MIDDLE) {
            cloneNode.setPos(NodeConstants.RIGHT);
            cloneNode.removeButton(NodeConstants.LEFT);
            cloneNode.addButtonListen(NodeConstants.RIGHT);

            // 把左子节点移动到右边
            for (MapNode childNode : getChildren2()) {
                MapNode cloneChild = childNode.clone();
                cloneNode.addChild(cloneChild, NodeConstants.RIGHT);
                cloneChild.transPos(NodeConstants.RIGHT);
            }
        }
        return cloneNode;
    }

    private StyleClassedTextArea cloneTextArea() {
        // EditableStyledDocument 是 StyleClassedTextArea 的内容（文本和样式）
        EditableStyledDocument<Collection<String>, String, Collection<String>> originalDoc
                = textArea.getContent();

        int length = originalDoc.getLength();
        if (length == 0) {
            return new StyleClassedTextArea(true);
        }

        // 获取只读快照
        ReadOnlyStyledDocument<Collection<String>, String, Collection<String>> snapshot
                = (ReadOnlyStyledDocument<Collection<String>, String, Collection<String>>)
                originalDoc.subSequence(0, length);

        // 基于快照构造新的可编辑文档
        StyleClassedTextArea cloneTextArea
                = new StyleClassedTextArea(new SimpleEditableStyledDocument<>(snapshot), true);
        cloneTextArea.layout();

        return cloneTextArea;
    }

    /**
     * 改变方向
     */
    public void transPos(byte pos) {
        this.pos = pos;
        transBtn(pos);
        for (MapNode child : getChildren1()) {
            child.transPos(pos);
        }
    }

    //———————————————————————————————————————————引用———————————————————————————————————————————

    public void addIncomingReference(MapNode node) {
        if (incomingReferences == null) {
            incomingReferences = new ArrayList<>();
        }
        incomingReferences.add(node);
    }

    public void removeIncomingReference(MapNode node) {
        incomingReferences.remove(node);
    }

    //———————————————————————————————————————————其他———————————————————————————————————————————

    public boolean isEmpty() {
        return children1.isEmpty() && children2.isEmpty() &&
                textArea.getText().isEmpty() && imageName == null;
    }

    @Override
    public String toString() {
        return textArea.getText();
    }

}