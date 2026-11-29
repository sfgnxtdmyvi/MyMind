package myMind.component.styledArea.textFlow;

import javafx.geometry.Rectangle2D;

/**
 * TextFlow 每一行的信息：
 * <p>
 * 起始字符偏移、长度（字符数）、中心 Y、宽、高
 */
class TextFlowLine {

    private Rectangle2D bounds;
    private final int start;
    private int length;
    private final double minY;
    private double width, height;

    TextFlowLine(int start, int length, double minY, double width, double height) {
        this.start = start;
        this.length = length;
        this.minY = minY;
        this.width = width;
        this.height = height;
    }

    Rectangle2D getBounds() {
        if (bounds == null) {
            bounds = new Rectangle2D(0, minY, width, height);
        }
        return bounds;
    }

    int getStart() {
        return start;
    }

    int getLength() {
        return length;
    }

    float getCenterY() {
        return (float) (minY + height / 2);
    }

    double getWidth() {
        return width;
    }

    double getHeight() {
        return height;
    }

    void setHeight(double h) {
        height = h;
        bounds = null;
    }

    void addLengthAndWidth(int len, double w) {
        length += len;
        width += w + 1;
        bounds = null;
    }

}
