package com.maktabati.app;

/** مدخل «الشاملة المتجددة»: النواة نفسها بمنفذ ومجلد بيانات مستقلين وواجهة الشاملة 3.65 */
public final class DeskShMain {
    private DeskShMain() { }
    public static void main(String[] args) throws Exception {
        String[] a = new String[args.length + 1];
        System.arraycopy(args, 0, a, 0, args.length);
        a[args.length] = "--sh";
        Desk.main(a);
    }
}
