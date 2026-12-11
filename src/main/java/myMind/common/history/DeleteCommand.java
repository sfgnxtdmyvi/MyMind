package myMind.common.history;

import myMind.common.constants.NodeConstants;
import myMind.component.MapNode;
import myMind.component.Subject;
import myMind.controller.SubjectController;

import java.util.List;

public class DeleteCommand implements Command {

    private final SubjectController subjectController;
    private final Subject subject;
    private final MapNode parentNode;
    private final MapNode deletedNode;
    private final List<MapNode> childrenOfParent;

    private final byte pos;
    // 是否保留子节点
    private boolean keepChildren;
    // 撤消时，插入原位置
    private final int index;
    private double translateY;

    public DeleteCommand(SubjectController subjectController, MapNode deletedNode, boolean keepChildren) {
        this.subjectController = subjectController;
        this.subject = subjectController.getSubject();
        this.parentNode = deletedNode.getParentNode();
        this.deletedNode = deletedNode;
        this.pos = deletedNode.getPos();
        childrenOfParent = parentNode.getChildren(pos);

        this.keepChildren = keepChildren;
        this.index = childrenOfParent.indexOf(deletedNode);
        if (childrenOfParent.size() != 1) {
            // 最后一个节点会切换到上一个节点，要上移，反之则下移
            if (index == childrenOfParent.size() - 1) {
                translateY = (this.deletedNode.getNodeHeight() + NodeConstants.GAP_Y) * NodeConstants.TRANSLATE_RATE;
            } else {
                translateY = -(this.deletedNode.getNodeHeight() + NodeConstants.GAP_Y) * NodeConstants.TRANSLATE_RATE;
            }
        }
    }

    @Override
    public void execute() {
        if (keepChildren) {
            List<MapNode> children = deletedNode.getChildren1();
            if (children.isEmpty()) {
                deleteNotRemain();
                keepChildren = false;
                return;
            }

            // 删除节点，子节点成为父节点的子节点
            int i = index;
            for (MapNode childNode : children) {
                parentNode.addChildAt(i, childNode, pos);
                i++;
            }
            // deletedNode 的子节点 List 中仍保留子节点，方便 undo
            subjectController.deleteNode(deletedNode, pos);

            subjectController.adjustChildrenX(parentNode, pos, childrenOfParent);
            // 删除前会改变选中节点 -> 失焦事件 -> adjust -> adjustChildrenY
            // 此时 deletedNode 还没删除，但是它的子节点都已经添加到 parentNode 中，子节点有2份，
            // 因此 adjustChildrenY 的结果是错误的，需要再调整一遍
            subjectController.adjustChildrenY(pos);
            subjectController.refreshLines(pos);
            MapNode lastChild = deletedNode.getLastChild();
            subjectController.setSelectedNode(lastChild, true);
        } else {
            deleteNotRemain();
        }
        subjectController.setSubjectTranslateY(translateY);
        subjectController.saveLater();
    }

    private void deleteNotRemain() {
        subjectController.deleteNode(deletedNode, pos);
        subjectController.getSubject().remove(deletedNode.getChildren1());

        subjectController.adjustChildrenY(pos);
        subjectController.refreshLines(pos);
    }

    @Override
    public void undo() {
        if (keepChildren) {
            double selfHeight = deletedNode.getHeight();
            List<MapNode> children = deletedNode.getChildren1();

            // 删除节点重新插入，该节点在父节点中的子节点删除
            for (MapNode childNode : children) {
                parentNode.removeChild(childNode, deletedNode, pos);
            }
            parentNode.addChildAt(index, deletedNode, pos);
            subject.addNode(deletedNode);

            subjectController.adjustChildrenX(parentNode, pos, childrenOfParent);
            double childrenHeight = deletedNode.getChildrenHeight(deletedNode.getChildren1());
            if (selfHeight > childrenHeight) {
                subjectController.adjustChildrenY(pos);
            }
            subjectController.refreshLines(pos);
        } else {
            undo(deletedNode, pos);
            parentNode.addChildAt(index, deletedNode, pos);

            subjectController.adjustChildrenY(pos);
            subjectController.refreshLines(pos);
        }

        subjectController.setSelectedNode(deletedNode, true);
        subjectController.setSubjectTranslateY(-translateY);
    }

    private void undo(MapNode parentNode, byte pos) {
        subject.addNode(parentNode);
        for (MapNode childNode : parentNode.getChildren(pos)) {
            undo(childNode, pos);
        }
    }

}