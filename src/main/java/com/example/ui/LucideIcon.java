package com.example.ui;

import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;

/**
 * Vector Lucide icons (24x24 viewBox, stroke-based) rendered natively via
 * JavaFX SVGPath.
 * Source: https://lucide.dev (ISC License).
 */
public enum LucideIcon {
        FOLDER(
                        "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"),
        FILE(
                        "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z",
                        "M14 2v4a2 2 0 0 0 2 2h4"),
        FILE_TEXT(
                        "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z",
                        "M14 2v4a2 2 0 0 0 2 2h4",
                        "M10 9H8",
                        "M16 13H8",
                        "M16 17H8"),
        SHEET(
                        "M3 5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5Z",
                        "M3 9h18",
                        "M3 15h18",
                        "M9 9v12",
                        "M15 9v12"),
        PRESENTATION(
                        "M2 3h20",
                        "M21 3v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V3",
                        "m7 21 5-5 5 5"),
        IMAGE(
                        "M3 5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5Z",
                        "M9 11a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z",
                        "m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21"),
        VIDEO(
                        "m16 13 5.223 3.482a.5.5 0 0 0 .777-.416V7.87a.5.5 0 0 0-.752-.432L16 10.5",
                        "M2 8a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8Z"),
        MUSIC(
                        "M9 18V5l12-2v13",
                        "M6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z",
                        "M18 19a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z"),
        FILE_ARCHIVE(
                        "M10 12v-1",
                        "M10 18v-2",
                        "M10 7V6",
                        "M14 2v4a2 2 0 0 0 2 2h4",
                        "M15.5 22H18a2 2 0 0 0 2-2V7l-5-5H6a2 2 0 0 0-2 2v16a2 2 0 0 0 .274 1.01",
                        "M10 22a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z"),
        LOG_IN(
                        "M15 3h4a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-4",
                        "m10 17 5-5-5-5",
                        "M15 12H3"),
        REFRESH_CW(
                        "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
                        "M21 3v5h-5",
                        "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
                        "M8 16H3v5"),
        LOG_OUT(
                        "M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4",
                        "m16 17 5-5-5-5",
                        "M21 12H9"),
        CHEVRON_RIGHT(
                        "m9 18 6-6-6-6"),
        ARROW_LEFT(
                        "m12 19-7-7 7-7",
                        "M19 12H5"),
        ARROW_RIGHT(
                        "M5 12h14",
                        "m12 5 7 7-7 7"),
        HOME(
                        "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
                        "M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"),
        FOLDER_PLUS(
                        "M12 10v6",
                        "M9 13h6",
                        "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z"),
        UPLOAD(
                        "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
                        "m17 8-5-5-5 5",
                        "M12 3v12"),
        DOWNLOAD(
                        "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
                        "m7 10 5 5 5-5",
                        "M12 15V3"),
        PENCIL(
                        "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
                        "m15 5 4 4"),
        TRASH_2(
                        "M3 6h18",
                        "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6",
                        "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2",
                        "M10 11v6",
                        "M14 11v6"),
        ROTATE_CCW(
                        "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
                        "M3 3v5h5"),
        STAR(
                        "M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z"),
        USERS(
                        "M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2",
                        "M16 3.128a4 4 0 0 1 0 7.744",
                        "M22 21v-2a4 4 0 0 0-3-3.87",
                        "M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8Z"),
        FOLDER_INPUT(
                        "M2 9V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H20a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-1",
                        "M2 13h10",
                        "m9 16 3-3-3-3"),
        SCISSORS(
                        "M6 9a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z",
                        "M8.12 8.12 12 12",
                        "M20 4 8.12 15.88",
                        "M6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z",
                        "M14.8 14.8 20 20"),
        CLIPBOARD_PASTE(
                        "M15 2H9a1 1 0 0 0-1 1v2c0 .6.4 1 1 1h6c.6 0 1-.4 1-1V3c0-.6-.4-1-1-1Z",
                        "M8 4H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2M16 4h2a2 2 0 0 1 2 2v2M11 14h10",
                        "m17 10 4 4-4 4"),
        SEARCH(
                        "M11 19a8 8 0 1 0 0-16 8 8 0 0 0 0 16Z",
                        "m21 21-4.3-4.3"),
        COPY(
                        "M8 10a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H10a2 2 0 0 1-2-2Z",
                        "M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"),
        LAYOUT_GRID(
                        "M3 3h7v7H3z",
                        "M14 3h7v7h-7z",
                        "M14 14h7v7h-7z",
                        "M3 14h7v7H3z"),
        LIST(
                        "M3 12h.01",
                        "M3 18h.01",
                        "M3 6h.01",
                        "M8 12h13",
                        "M8 18h13",
                        "M8 6h13"),
        ARROW_UP_NARROW_WIDE(
                        "m3 8 4-4 4 4",
                        "M7 4v16",
                        "M11 12h4",
                        "M11 16h7",
                        "M11 20h10"),
        ARROW_DOWN_WIDE_NARROW(
                        "m3 16 4 4 4-4",
                        "M7 20V4",
                        "M11 4h10",
                        "M11 8h7",
                        "M11 12h4"),
        X(
                        "M18 6 6 18",
                        "m6 6 12 12"),
        CHECK(
                        "M20 6 9 17l-5-5"),
        LINK(
                        "M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71",
                        "M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"),
        PALETTE(
                        "M12 22a1 1 0 0 1 0-20 10 9 0 0 1 10 9 5 5 0 0 1-5 5h-2.25a1.75 1.75 0 0 0-1.4 2.8l.3.4a1.75 1.75 0 0 1-1.4 2.8z"),
        STICKY_NOTE(
                        "M16 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V8Z",
                        "M15 3v4a2 2 0 0 0 2 2h4"),
        GLOBE(
                        "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Z",
                        "M2 12h20",
                        "M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10Z"),
        LOCK(
                        "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2Z",
                        "M7 11V7a5 5 0 0 1 10 0v4"),
        INFO(
                        "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20Z",
                        "M12 16v-4",
                        "M12 8h.01");

        private static final double VIEWBOX = 24.0;
        private static final double DEFAULT_STROKE_WIDTH = 1.0;

        private final String[] paths;

        LucideIcon(String... paths) {
                this.paths = paths;
        }

        public Node create(double size, Color color) {
                return create(size, color, DEFAULT_STROKE_WIDTH);
        }

        public Node create(double size, Color color, double strokeWidth) {
                return create(size, Color.TRANSPARENT, color, strokeWidth);
        }

        public Node createFilled(double size, Color fillColor, Color strokeColor, double strokeWidth) {
                return create(size, fillColor, strokeColor, strokeWidth);
        }

        private Node create(double size, Color fillColor, Color strokeColor, double strokeWidth) {
                double scale = size / VIEWBOX;

                Pane iconPane = new Pane();
                iconPane.setPrefSize(VIEWBOX, VIEWBOX);
                iconPane.setMinSize(VIEWBOX, VIEWBOX);
                iconPane.setMaxSize(VIEWBOX, VIEWBOX);

                for (String d : paths) {
                        SVGPath svg = new SVGPath();
                        svg.setContent(d);
                        svg.setFill(fillColor);
                        svg.setStroke(strokeColor);
                        svg.setStrokeWidth(strokeWidth);
                        svg.setStrokeLineCap(StrokeLineCap.ROUND);
                        svg.setStrokeLineJoin(StrokeLineJoin.ROUND);
                        iconPane.getChildren().add(svg);
                }

                iconPane.setScaleX(scale);
                iconPane.setScaleY(scale);

                // Wrap in a fixed-size Pane so JavaFX layout reserves the scaled dimensions
                // cleanly.
                Pane wrapper = new Pane(iconPane);
                wrapper.setPrefSize(size, size);
                wrapper.setMinSize(size, size);
                wrapper.setMaxSize(size, size);
                iconPane.setLayoutX((size - VIEWBOX) / 2.0);
                iconPane.setLayoutY((size - VIEWBOX) / 2.0);
                return wrapper;
        }
}
