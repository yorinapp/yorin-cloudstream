// Yorin stand-in for the Android class of the same name. There is no WebView here (WebView fails with a clear
// message); the class is here so extensions that set one up load.
package android.webkit;

public class ConsoleMessage {
    public enum MessageLevel { TIP, LOG, WARNING, ERROR, DEBUG }

    private final String message;
    private final String sourceId;
    private final int lineNumber;
    private final MessageLevel level;

    public ConsoleMessage(String message, String sourceId, int lineNumber, MessageLevel msgLevel) {
        this.message = message;
        this.sourceId = sourceId;
        this.lineNumber = lineNumber;
        this.level = msgLevel;
    }

    public MessageLevel messageLevel() { return level; }
    public String message() { return message; }
    public String sourceId() { return sourceId; }
    public int lineNumber() { return lineNumber; }
}
