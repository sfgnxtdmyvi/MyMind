package myMind.component.styledArea.textFlow;

import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.shape.ArcTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.text.HitInfo;
import javafx.scene.text.TextFlow;
import org.fxmisc.richtext.CharacterHit;
import org.fxmisc.richtext.model.TwoLevelNavigator;

import java.util.ArrayList;
import java.util.List;

import static org.fxmisc.richtext.model.TwoDimensional.Bias.Forward;

public class TextFlowExt extends TextFlow {

    private TextFlowLayout layout;

    private TextFlowLayout textLayout() {
        if (layout == null) {
            layout = new TextFlowLayout(this);
        }
        return layout;
    }

    public int getLineCount() {
        return textLayout().getLineCount();
    }

    /**
     * 获取 charIdx 所在行的第一个字符的全局偏移
     */
    int getLineStartPosition(int charIdx) {
        TwoLevelNavigator navigator = textLayout().getTwoLevelNavigator();
        int lineIndex = navigator.offsetToPosition(charIdx, Forward).getMajor();
        return navigator.position(lineIndex, 0).toOffset();
    }

    /**
     * 获取 charIdx 所在行的最后一个字符的全局偏移
     */
    int getLineEndPosition(int charIdx) {
        TwoLevelNavigator navigator = textLayout().getTwoLevelNavigator();
        int lineIndex = navigator.offsetToPosition(charIdx, Forward).getMajor() + 1;
        // 如果 charIdx 在最后一行，lineIndex 是最后一行 + 1，minor = 0，获取最后一个字符之后的插入点
        // 如果不在最后一行，minor = -1，获取下一行起点的前一个偏移，即当前行末
        int minor = lineIndex == getLineCount() ? 0 : -1;
        return navigator.position(lineIndex, minor).toOffset();
    }

    /**
     * 返回 charIdx 所在的行号
     */
    int getLineOfCharacter(int charIdx) {
        return textLayout().getTwoLevelNavigator().offsetToPosition(charIdx, Forward).getMajor();
    }

    /**
     * @param from       第一个字符的索引
     * @param to         最后一个字符的索引
     * @param offset     下划线相对文本底边的垂直偏移
     * @param waveRadius 波浪半径，>0 时画波浪线，否则画直线
     * @return 表示下划线的 PathElement 数组
     */
    PathElement[] getUnderlineShape(int from, int to, double offset, double waveRadius) {
        List<PathElement> result = new ArrayList<>();

        // shape: [MoveTo top L, LineTo top R, LineTo bottom R, LineTo bottom L, LineTo top L, *]
        PathElement[] shape = rangeShape(from, to);

        for (int i = 2; i < shape.length; i += 5) {
            LineTo right = (LineTo) shape[i];
            LineTo bottom = (LineTo) shape[i + 1];

            // snapToPixel：像素对齐，把浮点坐标取整到整数像素，避免元素边缘落在非整数像素上产生模糊或“毛边”
            // -2.5 是视觉微调，使下划线贴近文本底部
            double bottomY = snapSizeY(right.getY() + offset - 2.5);
            double leftX = snapSizeX(bottom.getX());
            double rightX = right.getX();

            // 都从左下角开始
            result.add(new MoveTo(leftX, bottomY));
            if (waveRadius <= 0) {
                result.add(new LineTo(snapSizeX(rightX), bottomY));
            } else {
                // 半径较大时横向拉伸，避免波浪太密
                double radiusX = waveRadius > 1 ? waveRadius * 1.25 : waveRadius;
                boolean sweep = true;
                while (leftX < rightX) {
                    leftX += waveRadius * 2;

                    // 除了最后一段，每次增加固定长度的波浪（waveRadius * 2）
                    // 最后一段波浪需要裁剪，而不是固定长度，避免溢出
                    // 需要计算 rightX 处的 bottomY 是多少
                    if (leftX > rightX) {
                        // To simplify the computation, we translate so that the center of the arc has x = 0,
                        // and the known endpoints have y = 0
                        double dx = rightX - (leftX - waveRadius);
                        double dxsq = dx * dx;
                        double rxsq = radiusX * radiusX;
                        double rysq = waveRadius * waveRadius;
                        double dy = waveRadius * (Math.sqrt(1 - dxsq / rxsq) - Math.sqrt(1 - rysq / rxsq));

                        bottomY = sweep ? bottomY - dy : bottomY + dy;
                        leftX = rightX;
                    }
                    result.add(new ArcTo(radiusX, waveRadius, 0.0, leftX, bottomY, false, sweep));
                    sweep = !sweep;
                }
            }
        }
        return result.toArray(new PathElement[0]);
    }

    public CharacterHit hitLine(double x, int lineIndex) {
        return hit(x, textLayout().getLineCenterY(lineIndex));
    }

    /**
     * hitTest 把二维坐标点，映射成一个字符索引
     * 对 TextFlow 的 hitTest 做增强
     */
    public CharacterHit hit(double x, double y) {
        TextFlowLine line = textLayout().getLine(y);
        Rectangle2D lineBounds = line.getBounds();

        HitInfo hit = hitTest(new Point2D(x, y));
        int charIdx = hit.getCharIndex();
        boolean leading = hit.isLeading();

        // 点在行底以下，按插入点处理
        if (y >= line.getBounds().getMaxY()) {
            return CharacterHit.insertionAt(charIdx);
        }

        if (!leading && getLineCount() > 1) {
            // 如果这是自动换行段落，且 character hit 位于当前行末尾，
            // 让 character hit 停留在当前行末尾，而不是跳到下一行开头
            leading = (getLineOfCharacter(charIdx) + 1 < getLineCount() &&
                    charIdx + 1 >= line.getStart() + line.getLength());
        }

        if (x < lineBounds.getMinX() || x > lineBounds.getMaxX()) {
            // x 在行外：返回插入点
            return leading ? CharacterHit.insertionAt(charIdx) : CharacterHit.insertionAt(charIdx + 1);
        } else {
            // x 在行内：返回字符前半或后半
            return leading ? CharacterHit.leadingHalfOf(charIdx) : CharacterHit.trailingHalfOf(charIdx);
        }
    }

}
