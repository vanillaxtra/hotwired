package dev.vanillaxtra.hotwired.features.manage;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.filter.CompositeFilter;

import java.util.ArrayList;
import java.util.List;

/** Console filters and appenders a plugin added to the server's logger and never took back. */
final class LogHooks {
    private LogHooks() {}

    /** Filters and handlers on java.util.logging, which plugin loggers go through. */
    static void removeFromJavaLogging(ClassLoader old, java.util.logging.Logger own) {
        clean(old, own); // Not always registered under a name, and the next copy shares its handlers.
        java.util.logging.LogManager manager = java.util.logging.LogManager.getLogManager();
        for (String name : java.util.Collections.list(manager.getLoggerNames())) {
            java.util.logging.Logger logger = manager.getLogger(name);
            if (logger != null) clean(old, logger);
        }
    }

    private static void clean(ClassLoader old, java.util.logging.Logger logger) {
        java.util.logging.Filter filter = logger.getFilter();
        if (Leftovers.from(old, filter)) logger.setFilter(before(old, filter));
        for (java.util.logging.Handler handler : logger.getHandlers()) {
            // A handler of Java's own, such as a file log, is the plugin's if its formatter or filter is.
            if (Leftovers.from(old, handler) || Leftovers.from(old, handler.getFormatter())
                    || Leftovers.from(old, handler.getFilter())) {
                logger.removeHandler(handler);
                handler.close();
            }
        }
    }

    /** A wrapping filter keeps the one it replaced; that one goes back. */
    private static java.util.logging.Filter before(ClassLoader old, java.util.logging.Filter filter) {
        try {
            for (int layer = 0; layer < 20 && Leftovers.from(old, filter); layer++) {
                java.util.logging.Filter wrapped = null;
                for (java.lang.reflect.Field field : filter.getClass().getDeclaredFields()) {
                    if (!java.lang.reflect.Modifier.isStatic(field.getModifiers()) && field.trySetAccessible()
                            && field.get(filter) instanceof java.util.logging.Filter held) wrapped = held;
                }
                filter = wrapped;
            }
        } catch (IllegalAccessException e) {
            return null;
        }
        return Leftovers.from(old, filter) ? null : filter;
    }

    static void remove(ClassLoader old) {
        LoggerContext context = (LoggerContext) LogManager.getContext(false);
        List<LoggerConfig> configs = new ArrayList<>(context.getConfiguration().getLoggers().values());
        configs.add(context.getConfiguration().getRootLogger());
        for (LoggerConfig config : configs) {
            config.getAppenders().forEach((name, appender) -> {
                if (Leftovers.from(old, appender)) config.removeAppender(name);
            });
            Filter filter = config.getFilter();
            Filter[] all = filter instanceof CompositeFilter many ? many.getFiltersArray()
                    : filter == null ? new Filter[0] : new Filter[]{filter};
            for (Filter one : all) {
                if (Leftovers.from(old, one)) config.removeFilter(one);
            }
        }
        context.updateLoggers();
    }
}
