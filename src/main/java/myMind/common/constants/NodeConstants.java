package myMind.common.constants;

public class NodeConstants {

    public static final int PADDING = 12;
    public static final int SELECTED_NODE_BORDER_WIDTH = 2;

    public static final double MIN_TEXTAREA_WIDTH = 1;
    public static final double MAX_TEXTAREA_WIDTH = 1000;

    public static final double MIN_NODE_WIDTH = 120;
    public static final double MIN_NODE_HEIGHT = 51;

    public static final double GAP_X = MIN_NODE_WIDTH / 4;
    public static final double GAP_Y = MIN_NODE_WIDTH / 5;
    public static final double ADD_LEFT_NODE_GAP_X = GAP_X + MIN_NODE_WIDTH;

    public static final double TRANSLATE_RATE = 0.5;
    public static final double TRANSLATE = -(51.42857142857143 + GAP_Y) * TRANSLATE_RATE;

    public static final byte LEFT = 0;
    public static final byte RIGHT = 1;
    public static final byte MIDDLE = 2;

    // 拖拽缩放
    public static final double RESIZE_THRESHOLD = 10.0;
    public static final double BUTTON_THRESHOLD = 15.0;

    public static String ADD = "+";
    public static String CLOSE = "×";
    public static String EXPAND_R = "▸";
    public static String EXPAND_L = "◂";

}
