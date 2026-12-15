package top.niunaijun.blackbox.fake.service;

public final class OwnInternetPermissionRegression {
    private static final int PID = 113;
    private static final int UID = 10048;
    private static final String INTERNET = "android.permission.INTERNET";
    private static final String CAMERA = "android.permission.CAMERA";
    private static int passed;

    public static void main(String[] args) {
        test(true,  new Object[]{INTERNET, PID, UID, 0});
        test(false, new Object[]{INTERNET, PID, UID, 1});
        test(false, new Object[]{INTERNET, PID + 1, UID, 0});
        test(false, new Object[]{INTERNET, PID, UID + 1, 0});
        test(false, new Object[]{INTERNET, -1, UID, 0});
        test(false, new Object[]{INTERNET, PID, UID, null});
        test(false, new Object[]{INTERNET, PID, UID});
        test(false, new Object[]{INTERNET, (long) PID, UID, 0});
        test(false, new Object[]{CAMERA, PID, UID, 0});
        test(false, new Object[]{null, PID, UID, 0});
        test(false, null);
        expect(OwnInternetPermission.declared(new String[]{CAMERA, INTERNET}));
        expect(!OwnInternetPermission.declared(new String[]{CAMERA, null}));
        expect(!OwnInternetPermission.declared(new String[0]));
        expect(!OwnInternetPermission.declared(null));
        System.out.println("PASS: " + passed + " targeted permission scope and declaration checks");
    }

    private static void test(boolean expected, Object[] query) {
        expect(OwnInternetPermission.matches(query, PID, UID) == expected);
    }

    private static void expect(boolean pass) {
        if (!pass) throw new AssertionError("Failed after " + passed + " successful checks");
        passed++;
    }
}
