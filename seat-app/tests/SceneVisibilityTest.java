package com.aerodrive.headunit;

public class SceneVisibilityTest {
    public static void main(String[] args) {
        SceneVisibility state = new SceneVisibility();
        require(!state.shouldRender());
        state.setWindowVisible(true);
        require(state.shouldRender());
        state.setReverseActive(true);
        require(!state.shouldRender());
        state.setWindowVisible(false);
        state.setWindowVisible(true);
        require(!state.shouldRender());
        state.setWindowVisible(false);
        state.setReverseActive(false);
        require(!state.shouldRender());
        state.setWindowVisible(true);
        require(state.shouldRender());
        System.out.println("Scene visibility checks passed");
    }

    private static void require(boolean value) {
        if (!value) throw new AssertionError("Unexpected scene visibility");
    }
}
