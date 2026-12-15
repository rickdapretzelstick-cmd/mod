package dev.rick.jjk.compat.client;

/** Names for 1.21.5+'s GUI pipelines; on 1.20.1 GUI blits just use the position-texture shader. */
public final class RenderPipelines {
    private RenderPipelines() {}

    public enum Pipeline { GUI_TEXTURED }

    public static final Pipeline GUI_TEXTURED = Pipeline.GUI_TEXTURED;
}
