package runo.playtest;

import runo.book.Page;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** Drawing must give back what it takes: a leak in the lights once ate a gigabyte in twenty seconds, and no other scene noticed. */
final class LeakScene {
    /** Megabytes the whole game holds, Java's and everybody else's; 0 where the system does not say. */
    static long held() {
        try {
            for (var l : Files.readAllLines(Path.of("/proc/self/status"))) if (l.startsWith("VmRSS")) return Long.parseLong(l.replaceAll("\\D", "")) / 1024;
        } catch (IOException e) {
            return 0;
        }
        return 0;
    }

    static void run() {
        fresh(Page.PLUMB, Page.STAKE, Page.WELL);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.PLUMB);
        rest(60);
        long before = held();
        rest(240);
        long more = held() - before;
        check("the lights give their memory back", more < 250, more + " MB more");
        // A wide cut that never stands still: what is shown of it is made again in every tick.
        hover(0.5, Land.height(0, 0) + 14, -18, 0.5, Land.height(0, 0), 0.5);
        page(Page.WELL);
        down(sneak());
        wheel(8);
        up(sneak());
        button(USE, true);
        rest(2);
        wheel(12);
        rest(40);
        before = held();
        for (int i = 0; i < 60; i++) {
            wheel(i % 2 == 0 ? 4 : -4);
            rest(4);
        }
        more = held() - before;
        button(USE, false);
        check("a hole that is still being drawn gives it back too", more < 250, more + " MB more");
    }
}
