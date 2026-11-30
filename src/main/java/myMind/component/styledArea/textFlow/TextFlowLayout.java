package myMind.component.styledArea.textFlow;

import javafx.beans.Observable;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.fxmisc.richtext.model.TwoLevelNavigator;

import java.util.ArrayList;
import java.util.List;

/**
 * TextFlow 的行布局计算器
 * <p>
 * TextFlow 只知道自己有哪些子节点，不知道“行”，TextFlowLayout 负责获取 TextFlow 每一行的信息
 */
class TextFlowLayout {

    private final TextFlow flow;
    private final List<TextFlowLine> lines = new ArrayList<>();
    // -1 表示缓存失效，需要重新计算
    private int lineCount = -1;

    private static final TextFlowLine EMPTY_LINE = new TextFlowLine(0, 0, 0, 0, 0);

    TextFlowLayout(TextFlow tf) {
        tf.getChildren().addListener((Observable _) -> lineCount = -1);
        tf.widthProperty().addListener((Observable _) -> lineCount = -1);
        flow = tf;
    }

    double getLineCenterY(int lineNo) {
        return getLineCount() > 0 ? lines.get(lineNo).getCenterY() : 1.0f;
    }

    int getLineLength(int lineNo) {
        return getLine(lineNo).getLength();
    }

    TextFlowLine getLine(int lineNo) {
        return getLineCount() > 0 ? lines.get(lineNo) : EMPTY_LINE;
    }

    /**
     * 获取第一个满足 y < 该行最大 Y 的行；
     * 如果找不到，则返回最后一行
     */
    TextFlowLine getLine(double y) {
        final int lineCount = getLineCount();
        if (lineCount < 1) return EMPTY_LINE;
        return lines.stream()
                .filter(line -> y < line.getBounds().getMaxY())
                .findFirst()
                .orElse(lines.get(lineCount - 1));
    }

    /**
     * 遍历 TextFlow 的受管子节点，计算行数和每行的信息
     */
    int getLineCount() {
        if (lineCount > -1) return lineCount;

        lineCount = 0;
        lines.clear();
        double totLines = 0.0, prevMaxY = -1.0;
        // 当前已经处理过的字符偏移
        int totCharSoFar = 0;

        for (Node node : flow.getChildrenUnmodifiable()) {
            if (!node.isManaged()) continue;

            // 如果不是 Text，长度算 1
            int length = (node instanceof Text) ? ((Text) node).getText().length() : 1;
            // PathElement 是路径，用 5个 PathElement 表示一个矩形，即一行的范围，
            // 每有一行就会返回 5个 PathElement，表示该节点覆盖的矩形路径
            PathElement[] shape = flow.rangeShape(totCharSoFar, totCharSoFar + length);
            double curLines = Math.max(1.0, Math.floor(shape.length / 5.0));

            Bounds nodeBounds = node.getBoundsInParent();
            double nodeMinY = Math.max(0.0, nodeBounds.getMinY());

            // 交错的多行节点
            if (curLines > 1.0) {
                // 第一行或最后一行与其他结点连接，避免重复计数
                if (totLines > 0.0) curLines--;
                totLines += curLines;
            } else if (nodeMinY >= prevMaxY) {
                // 单行节点，并且位于上一行下方，说明进入新行
                totLines++;
            }

            // 增加新的行
            if (lines.size() < totLines) {
                if (shape.length == 0) {
                    lines.add(new TextFlowLine(
                            totCharSoFar, length, nodeMinY, nodeBounds.getWidth(), nodeBounds.getHeight()));
                    totCharSoFar += length;
                } else for (int i = 1; i < shape.length; i += 5) {
                    LineTo topLine = (LineTo) shape[i];
                    // LineTo 的 x、y 是终点的坐标
                    double lineMaxX = topLine.getX();
                    double lineMinY = topLine.getY();
                    // shape[i + 1] 是右边的线
                    double charHeight = ((LineTo) shape[i + 1]).getY() - lineMinY;
                    // 右边的线中间的点，即最后一个字符的右边
                    Point2D endPoint = new Point2D(lineMaxX - 1, lineMinY + charHeight / 2);

                    // 用 hitTest 查这个点的字符索引，从而得到这段的字符数
                    // hitTest 内部查询 TextFlow 布局，与当前 Text 无关
                    int segLen = flow.hitTest(endPoint).getCharIndex();
                    segLen -= totCharSoFar - 1;

                    // 该段是跨行文本接在上一行末尾，应调整上一行而不是新增行
                    if (i == 1 && nodeMinY < prevMaxY) {
                        // shape[i - 1] 是左上角的点
                        adjustLine(segLen, lineMaxX - ((MoveTo) shape[i - 1]).getX(), charHeight);
                    } else {
                        lines.add(new TextFlowLine(totCharSoFar, segLen, lineMinY, lineMaxX, charHeight));
                    }

                    totCharSoFar += segLen;
                }
            } else {
                // 当前节点还在这一行，合并到当前行
                adjustLine(length, nodeBounds.getWidth(), nodeBounds.getHeight());
                totCharSoFar += length;
            }
            prevMaxY = Math.max(prevMaxY, nodeBounds.getMaxY());
        }
        lineCount = (int) totLines;
        if (lineCount > 0) return lineCount;

        lineCount = -1;
        return 0;
    }

    /**
     * TwoLevelNavigator 用于一维字符偏移与二维的“行号 + 行内偏移”之间的转换
     * major = 行号，minor = 行内字符偏移
     */
    TwoLevelNavigator getTwoLevelNavigator() {
        return new TwoLevelNavigator(this::getLineCount, this::getLineLength);
    }

    /**
     * 把节点的长度和宽度合并到最后一行，并更新行高
     * 用于同一行内存在多个 Text 或内嵌 Node 的情况
     */
    private void adjustLine(int length, double width, double height) {
        TextFlowLine line = lines.getLast();
        line.addLengthAndWidth(length, width);
        if (height > line.getHeight()) {
            line.setHeight(height);
        }
    }

}
