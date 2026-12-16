package app.yorin.extensionhost.ios;

/**
 * Runs the example extension's flow against the demo site (extension-host DemoSite) and prints each step's time:
 * `IosSelfTest <dataDir> <repo index URL>`. For the iPhone runtime's command-line probe.
 */
public final class IosSelfTest {
    private IosSelfTest() {}

    public static void main(String[] args) {
        long t0 = System.nanoTime();
        IosHost.start(args[0], "");
        step("start", t0, "");
        String repo = args[1];
        String index = step("repo", "{\"url\":\"" + repo + "\"}");
        String fingerprint = between(index, "\"signingKey\":\"", "\"");
        String apk = repo.substring(0, repo.lastIndexOf('/') + 1) + "apk/example.apk";
        step("install", "{\"apkUrl\":\"" + apk + "\",\"pkgName\":\"app.yorin.example.mihon\",\"signingKeys\":[\"" + fingerprint + "\"]}");
        String sources = step("sources", "{}");
        String source = between(sources, "\"id\":\"", "\"");
        String popular = step("popular", "{\"source\":\"" + source + "\",\"page\":1}");
        step("popular", "{\"source\":\"" + source + "\",\"page\":2}");
        step("search", "{\"source\":\"" + source + "\",\"page\":1,\"query\":\"moon\"}");
        String manga = "{\"url\":\"" + between(popular, "\"url\":\"", "\"") + "\",\"title\":\"x\"}";
        step("details", "{\"source\":\"" + source + "\",\"manga\":" + manga + "}");
        String chapters = step("chapters", "{\"source\":\"" + source + "\",\"manga\":" + manga + "}");
        String chapter = "{\"url\":\"" + between(chapters, "\"url\":\"", "\"") + "\",\"name\":\"x\"}";
        step("pages", "{\"source\":\"" + source + "\",\"chapter\":" + chapter + "}");
        Runtime rt = Runtime.getRuntime();
        System.out.printf("heap used %d MB of %d MB, total %.0f ms%n", (rt.totalMemory() - rt.freeMemory()) >> 20,
            rt.totalMemory() >> 20, (System.nanoTime() - t0) / 1e6);
    }

    private static String step(String method, String args) {
        long t = System.nanoTime();
        String answer = IosHost.call(method, args);
        return step(method, t, answer);
    }

    private static String step(String method, long started, String answer) {
        String shown = answer.length() > 300 ? answer.substring(0, 300) + "…" : answer;
        System.out.printf("%-9s %6.0f ms  %s%n", method, (System.nanoTime() - started) / 1e6, shown);
        return answer;
    }

    private static String between(String s, String start, String end) {
        int a = s.indexOf(start);
        if (a < 0) return "";
        a += start.length();
        return s.substring(a, s.indexOf(end, a));
    }
}
