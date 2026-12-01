package top.fnaio.direct;

public final class DownloadPolicyTest {
    private static int count;
    private static void check(boolean value) { count++; if (!value) throw new AssertionError("case " + count); }
    public static void main(String[] args) {
        AccessRoute route = new AccessRoute("https://direct.example:1025/dsh");
        check(DownloadPolicy.serviceUrl(route, route.entry()));
        check(DownloadPolicy.serviceUrl(route, route.entry() + "/files/a.pdf?download=1"));
        check(DownloadPolicy.serviceUrl(route, route.entry() + "?token=secret"));
        check(!DownloadPolicy.serviceUrl(route, "https://direct.example/dsh/file"));
        check(!DownloadPolicy.serviceUrl(route, "https://direct.example:1026/dsh/file"));
        check(!DownloadPolicy.serviceUrl(route, "https://direct.example:1025/other/file"));
        check(!DownloadPolicy.serviceUrl(route, "https://secret@direct.example:1025/dsh/file"));
        check(!DownloadPolicy.serviceUrl(route, route.entry() + "/../api/file"));
        check(!DownloadPolicy.serviceUrl(route, route.entry() + "/%2e%2e/file"));
        check(!DownloadPolicy.serviceUrl(route, route.entry() + "/a%2ffile"));
        check(!DownloadPolicy.serviceUrl(route, route.entry() + "/a%5cfile"));
        check(!DownloadPolicy.serviceUrl(null, route.entry()));
        check(DownloadPolicy.localUrl(route, route.entry(), "blob:https://direct.example:1025/id"));
        check(!DownloadPolicy.localUrl(route, route.entry(), "blob:https://other.example/id"));
        check(!DownloadPolicy.localUrl(route, "https://direct.example:1025/other/page", "blob:https://direct.example:1025/id"));
        check(!DownloadPolicy.localUrl(route, route.entry(), "blob:null/id"));
        check(DownloadPolicy.localUrl(route, route.entry(), "data:text/plain;base64,SGk="));
        check(!DownloadPolicy.localUrl(route, route.entry(), "file:///private/file"));
        check(!DownloadPolicy.localUrl(route, route.entry(), "data:" + "a".repeat(8 * 1024 * 1024)));
        check(DownloadPolicy.filename("https://direct.example/a.pdf?token=secret", null).equals("a.pdf"));
        check(DownloadPolicy.filename("https://direct.example/download", "attachment; filename=report.pdf").equals("report.pdf"));
        check(DownloadPolicy.filename("https://direct.example/download", "attachment; filename=\"报告.pdf\"").equals("报告.pdf"));
        check(DownloadPolicy.filename("https://direct.example/download", "attachment; filename*=UTF-8''%E6%8A%A5%E5%91%8A.pdf").equals("报告.pdf"));
        check(DownloadPolicy.filename("https://direct.example/download", "attachment; filename*=UTF-8''a+b.txt").equals("a+b.txt"));
        check(DownloadPolicy.safeName("../../file.txt").indexOf('/') == -1);
        check(DownloadPolicy.safeName("x\\y\n.txt").equals("x_y_.txt"));
        check(DownloadPolicy.safeName(" .. ").equals("下载文件.bin"));
        check(DownloadPolicy.safeName("a".repeat(200) + ".xlsx").length() == 120);
        check(DownloadPolicy.safeName("a".repeat(200) + ".xlsx").endsWith(".xlsx"));
        check(DownloadPolicy.mime("application/pdf; charset=UTF-8").equals("application/pdf"));
        check(DownloadPolicy.mime("text/plain\r\nBad: header").equals("application/octet-stream"));
        check(DownloadPolicy.mime(null).equals("application/octet-stream"));
        check(DownloadPolicy.MAX_BYTES == 268435456);
        check(DownloadPolicy.CHUNK_BYTES == 65536);
        System.out.println("DownloadPolicy: " + count + " tests passed");
    }
}
