package com.fimkov.witchsatelier.client;


/**
 * Whether the page screen shows the rub under way (the points not yet sent) over a page's ink. Only while the rag is
 * down: once it is lifted the rub's last point is kept only to start the next rub, and showing it went on rubbing out,
 * on screen, every stroke drawn later round the spot where the last rub ended, until the screen was opened again.
 */
final class LiveRub {
    private LiveRub() {}

    static boolean shown(boolean erasing, int rubCount, int rubPage, int page) {
        return erasing && rubCount > 0 && rubPage == page;
    }
}
