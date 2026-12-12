package night.touch;

/** A headless check of menu hit targets, independent of Android and game data. */
public final class TitleCheck {
    private static void check(boolean expected, String item) {
        if (!expected) throw new AssertionError(item);
    }

    public static void main(String[] args) {
        for (int i=0; i<9; i++)
            check(TitleLayout.hit(false, 123, 196+i*28)==i, TitleLayout.ROWS[i]);
        for (int i=0; i<7; i++)
            for (int x : new int[]{212,356,437})
                check(TitleLayout.hit(true, x, 87+i*41)==i, TitleLayout.HELP[i]);
        for (int i=7; i<11; i++)
            check(TitleLayout.hit(true, i%2==1 ? 210 : 405, i>8 ? 413 : 374)==i, TitleLayout.HELP[i]);
        check(TitleLayout.hit(false, 400, 196)==-1, "empty area");
        check(TitleLayout.hit(true, 500, 458)==-1, "help text");
        check(TitleLayout.repositoryHit(false,true,430,467), "title link");
        check(TitleLayout.repositoryHit(false,false,320,453), "import link");
        check(!TitleLayout.repositoryHit(true,true,430,467), "settings");
        check(!TitleLayout.repositoryHit(false,true,670,467), "letterbox");
        check(!TitleLayout.repositoryHit(false,true,250,467), "copyright");
        check(!TitleLayout.repositoryHit(false,true,328,444), "menu caption");
        System.out.println("Title layout OK: 9 menu items, 11 settings and GitHub link bounds");
    }
}
