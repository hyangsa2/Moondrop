package moondrop.client.boot;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;

/** 게임의 모든 로그(INFO 이상)를 부팅 화면으로 보낸다. */
final class BootAppender extends AbstractAppender {
    BootAppender() {
        super("MoondropBoot", null, null, true);
    }

    @Override
    public void append(LogEvent event) {
        Level level = event.getLevel();
        int kind = level.isMoreSpecificThan(Level.ERROR) ? BootLog.ERROR
                : level.isMoreSpecificThan(Level.WARN) ? BootLog.WARN : BootLog.INFO;
        String logger = event.getLoggerName();
        if (logger == null || logger.isEmpty()) {
            logger = "root";
        } else {
            logger = logger.substring(logger.lastIndexOf('.') + 1);
        }
        String msg = event.getMessage() == null ? "" : event.getMessage().getFormattedMessage();
        int nl = msg.indexOf('\n');
        if (nl >= 0) {
            msg = msg.substring(0, nl);
        }
        if (msg.length() > 200) {
            msg = msg.substring(0, 200) + "…";
        }
        BootLog.add(kind, logger, msg);
    }
}
