package myMind.common.util;

import myMind.component.MapNode;

public class CloneNodeUtil {

    private static final ThreadLocal<MapNode> nodeHolder = new ThreadLocal<>();

    public static void setCloneNode(MapNode node) {
        nodeHolder.set(node);
    }

    public static MapNode getCloneNode() {
        MapNode mapNode = nodeHolder.get();
        nodeHolder.remove();
        return mapNode;
    }

}
