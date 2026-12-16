package app.yorin.extensionhost.ios;

import app.yorin.extensionhost.HostHttp;
import app.yorin.extensionhost.HostRequest;
import app.yorin.extensionhost.HostResponse;
import kotlin.Pair;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * [HostHttp] on the iPhone: the app registers {@link #execute0} (RegisterNatives), which sends the request with
 * URLSession, follows no redirects and keeps no cookies. It answers {code, message, headers (name, value, ...), body}
 * or throws IOException.
 */
public final class NativeHostHttp implements HostHttp {

    private static native Object[] execute0(String method, String url, String[] headers, byte[] body, long timeoutMillis)
        throws IOException;

    @Override
    public HostResponse execute(HostRequest request) throws IOException {
        List<Pair<String, String>> sent = request.getHeaders();
        String[] headers = new String[sent.size() * 2];
        for (int i = 0; i < sent.size(); i++) {
            headers[2 * i] = sent.get(i).getFirst();
            headers[2 * i + 1] = sent.get(i).getSecond();
        }
        Object[] answer = execute0(request.getMethod(), request.getUrl(), headers, request.getBody(), request.getTimeoutMillis());
        String[] names = (String[]) answer[2];
        List<Pair<String, String>> received = new ArrayList<>(names.length / 2);
        for (int i = 0; i + 1 < names.length; i += 2) received.add(new Pair<>(names[i], names[i + 1]));
        byte[] body = (byte[]) answer[3];
        return new HostResponse((Integer) answer[0], (String) answer[1], received, body == null ? new byte[0] : body);
    }
}
