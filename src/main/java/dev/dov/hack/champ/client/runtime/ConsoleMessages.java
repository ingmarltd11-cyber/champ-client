package dev.dov.hack.champ.client.runtime;

import org.mozilla.javascript.Context;
import org.slf4j.Logger;

public final class ConsoleMessages {
    private ConsoleMessages() {
    }

    public static void info(Logger logger, Object[] arguments) {
        logger.info("{}", format(arguments));
    }

    public static void warn(Logger logger, Object[] arguments) {
        logger.warn("{}", format(arguments));
    }

    public static void error(Logger logger, Object[] arguments) {
        logger.error("{}", format(arguments));
    }

    public static void debug(Logger logger, Object[] arguments) {
        logger.debug("{}", format(arguments));
    }

    
    public static String format(Object[] arguments) {
        if (arguments.length == 0) {
            return "";
        }
        StringBuilder message = new StringBuilder();
        for (int index = 0; index < arguments.length; index++) {
            if (index > 0) {
                message.append(' ');
            }
            message.append(Context.toString(arguments[index]));
        }
        return message.toString();
    }
}
