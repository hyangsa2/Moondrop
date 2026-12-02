package moondrop.client.boot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;

import moondrop.client.Moondrop;

/**
 * 부팅 로그 수집기. 여러 스레드에서 동시에 기록된다.
 *
 * <ul>
 *   <li>게임 로그(log4j) 전체: {@link BootAppender}</li>
 *   <li>리소스 리로드 단계별 시작/완료와 소요 시간: SimpleReloadInstanceMixin</li>
 *   <li>시스템 정보: 시작 시 한 번</li>
 * </ul>
 */
public final class BootLog {
    public static final int INFO = 0;
    public static final int WARN = 1;
    public static final int ERROR = 2;
    public static final int OK = 3;
    public static final int START = 4;
    public static final int SYS = 5;

    private static final int MAX = 600;
    public static final long T0 = System.nanoTime();

    public static final class Entry {
        public final long seq;
        public final double seconds;
        public final int kind;
        public final String source;
        public final String text;

        Entry(long seq, double seconds, int kind, String source, String text) {
            this.seq = seq;
            this.seconds = seconds;
            this.kind = kind;
            this.source = source;
            this.text = text;
        }
    }

    private static final ArrayDeque<Entry> lines = new ArrayDeque<>(MAX);
    private static final Map<String, Long> running = new LinkedHashMap<>();
    private static long seq;
    private static int stagesDone;
    private static boolean installed;

    private BootLog() {}

    /** 가능한 한 일찍(Main.main 시작) 호출. */
    public static synchronized void begin() {
        if (installed) {
            return;
        }
        installed = true;
        Runtime rt = Runtime.getRuntime();
        add(SYS, "moondrop", Moondrop.NAME.toLowerCase() + " " + Moondrop.VERSION + " booting minecraft 1.16.1");
        add(SYS, "jvm", "java " + System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")"
                + "  heap max " + (rt.maxMemory() >> 20) + " MB");
        add(SYS, "os", System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " " + System.getProperty("os.arch") + "  " + rt.availableProcessors() + " logical cpus");
        try {
            installAppender();
            add(OK, "boot", "attached to game log");
        } catch (Throwable t) {
            add(WARN, "boot", "could not attach to game log: " + t);
        }
    }

    private static void installAppender() {
        LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
        Configuration cfg = ctx.getConfiguration();
        BootAppender appender = new BootAppender();
        appender.start();
        cfg.addAppender(appender);
        cfg.getRootLogger().addAppender(appender, Level.INFO, null);
        ctx.updateLoggers();
    }

    public static synchronized void add(int kind, String source, String text) {
        if (lines.size() >= MAX) {
            lines.removeFirst();
        }
        lines.addLast(new Entry(++seq, (System.nanoTime() - T0) / 1e9, kind, source, text));
    }

    public static synchronized void stageStart(String name) {
        running.put(name, System.nanoTime());
        add(START, "reload", name);
    }

    public static synchronized void stageDone(String name, Throwable error) {
        Long start = running.remove(name);
        long ms = start == null ? 0 : (System.nanoTime() - start) / 1_000_000L;
        stagesDone++;
        if (error == null) {
            add(OK, "reload", name + "  " + ms + " ms");
        } else {
            add(ERROR, "reload", name + " failed: " + error);
        }
    }

    public static synchronized long lastSeq() {
        return seq;
    }

    /** seq 가 from 보다 큰 줄 중 마지막 max 개. */
    public static synchronized List<Entry> since(long from, int max) {
        List<Entry> out = new ArrayList<>();
        for (Entry e : lines) {
            if (e.seq > from) {
                out.add(e);
            }
        }
        return out.size() > max ? new ArrayList<>(out.subList(out.size() - max, out.size())) : out;
    }

    public static synchronized List<String> runningStages() {
        return new ArrayList<>(running.keySet());
    }

    public static synchronized int stagesDone() {
        return stagesDone;
    }
}
