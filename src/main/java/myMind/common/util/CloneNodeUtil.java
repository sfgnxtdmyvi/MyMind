package myMind.common.util;

import lombok.Setter;
import myMind.component.MapNode;

public class CloneNodeUtil {

    @Setter
    private static MapNode cloneNode;

    public static MapNode getCloneNode() {
        MapNode mapNode = cloneNode;
        cloneNode = null;
        return mapNode;
    }

}
