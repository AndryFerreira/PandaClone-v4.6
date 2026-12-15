package top.niunaijun.blackbox.fake.service;

/** Scope the compatibility mapping to a guest's own INTERNET check on the default device. */
final class OwnInternetPermission {
    private static final String INTERNET = "android.permission.INTERNET";
    private static final int DEFAULT_DEVICE = 0;

    private OwnInternetPermission() {}

    static boolean matches(Object[] args, int pid, int syntheticUid) {
        return args != null && args.length == 4 && pid > 0 && syntheticUid > 0
                && INTERNET.equals(args[0]) && Integer.valueOf(pid).equals(args[1])
                && Integer.valueOf(syntheticUid).equals(args[2])
                && Integer.valueOf(DEFAULT_DEVICE).equals(args[3]);
    }

    static boolean declared(String[] permissions) {
        if (permissions == null) return false;
        for (String permission : permissions) {
            if (INTERNET.equals(permission)) return true;
        }
        return false;
    }
}
