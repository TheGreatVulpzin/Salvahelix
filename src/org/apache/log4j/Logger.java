package org.apache.log4j;

/** Substituto minimo do log4j 1.2 (biblioteca abandonada): o SoundHelix so precisa destes metodos. */
public class Logger {
    private static final Logger L = new Logger();
    public static Logger getLogger(String name) { return L; }
    public static Logger getLogger(Class<?> c) { return L; }
    public void trace(Object o) {}
    public void debug(Object o) {}
    public void debug(Object o, Throwable t) {}
    public void info(Object o) {}
    public void warn(Object o) { System.err.println(o); }
    public void warn(Object o, Throwable t) { System.err.println(o + ": " + t); }
    public void error(Object o) { System.err.println(o); }
    public void error(Object o, Throwable t) { System.err.println(o + ": " + t); }
    public boolean isDebugEnabled() { return false; }
    public boolean isInfoEnabled() { return false; }
    public boolean isTraceEnabled() { return false; }
    public boolean isEnabledFor(Priority p) { return false; }
    public void log(Priority p, Object o) {}
}
