package night.touch;

/** Coordinates in title00's 640 by 480 canvas. The menu sheet has paired white and grey sprites. */
final class TitleLayout {
    static final String REPO = "github.com/gangqipengye-hub/dongfangyongyechao";
    static final String[] ROWS = {"开始游戏", "额外关卡", "符卡练习", "关卡练习", "观看回放",
            "查看成绩", "音乐室", "触控与游戏设置", "退出游戏"};
    static final String[] KEYS = {"right","free","toggle","fire","smooth","unlock"};
    static final String[] NAMES = {"右侧触控板","不限移速","点按切换队友","持续射击","120 帧显示","全部解锁"};
    static final String[] HELP = {
            "按手指滑动的距离移动，100% 对应画面上的相同距离",
            "关闭后改用左手，另一侧轻点释放符卡",
            "快速滑动不受原版移速限制，切换队友也不减速",
            "组队时点切妖或切人，关闭后改为按住切妖",
            "开火不受抬手、换指或切换队友影响",
            "高刷屏每两次游戏更新之间补画一帧，关闭后为 60 帧",
            "开放所有角色、关卡与符卡，不写入成绩和回放",
            "打开游戏内原版设置", "导入自己的游戏数据", "恢复触控默认设置", "返回标题画面"
    };
    // Texture X, Y, width and the destination X for each settled title animation.
    private static final int[][] ART = {
            {0,0,80,96}, {80,0,160,54}, {352,32,160,74}, {240,0,192,64},
            {0,32,96,32}, {96,32,96,112}, {192,32,160,88}, {400,416,96,40}, {384,160,64,64}
    };
    interface Canvas {
        void background(boolean settings);
        void logo();
        void sprite(int sx, int sy, int width, int x, int y);
        void text(String s, int x, int y, int size, boolean lit);
    }

    static void title(Canvas c, int selected, boolean unlock) {
        c.background(false);
        c.logo();
        for (int i = 0; i < ART.length; i++) {
            int[] art = ART[i];
            c.sprite(art[0],art[1]+(i == selected ? 0 : 64),art[2],art[3],180+28*i);
        }
        String label = !unlock && (selected==1 || selected==2)
                ? "开启全部解锁后可直接进入" : ROWS[selected];
        c.text(label, 320, 446, 15, true);
        c.text(REPO, 476, 467, 11, true);
    }

    static void options(Canvas c, int selected, int gain, boolean[] enabled) {
        c.background(true);
        c.sprite(400,416,96,272,22);
        c.text("滑动灵敏度",212,87,19,selected==0);
        int x = 396 - (Integer.toString(gain).length()+1)*16;
        for (char digit : Integer.toString(gain).toCharArray()) {
            c.sprite((digit-'0')*32,selected==0?256:320,32,x,71);
            x += 32;
        }
        c.sprite(480,selected==0?256:320,32,x,71);
        for(int i=0; i<KEYS.length; i++) {
            int y = 128+41*i;
            c.text(NAMES[i],212,y,19,selected==i+1);
            c.sprite(0,enabled[i]?288:352,48,341,y-16);
            c.sprite(48,enabled[i]?352:288,48,412,y-16);
        }
        c.text("游戏设置",209,374,18,selected==7);
        c.text("导入数据",401,374,18,selected==8);
        c.sprite(144,selected==9 ? 160:224,96,161,397);
        c.sprite(384,selected==10 ? 160:224,64,369,397);
        c.text(HELP[selected],320,454,15,true);
    }

    static int hit(boolean options, float x, float y) {
        if(!options) return x>=0 && x<=300 && y>=182 && y<434 ? (int)((y-182)/28) : -1;
        if(x<86 || x>548 || y<67 || y>=437) return -1;
        if(y<354) return (int)((y-67)/41);
        return (y<394 ? 7 : 9) + (x<310 ? 0:1);
    }

    static boolean repositoryHit(boolean options, boolean hasArt, float x, float y) {
        if (options) return false;
        return hasArt ? x >= 314 && x < 640 && y >= 453 && y < 480
                : x >= 130 && x <= 510 && y >= 436 && y < 472;
    }
}
