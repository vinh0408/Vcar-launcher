import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

public class RoadAlertsTest {
    static int fail = 0;
    static void eq(Object a, Object b, String m) {
        if (!String.valueOf(a).equals(String.valueOf(b))) {
            fail++;
            System.out.println("FAIL " + m + ": " + a + " != " + b);
        }
    }

    public static void main(String[] x) throws Exception {
        Class<?> c = Class.forName("com.lamslab.launcher.RoadAlerts");
        Class<?> ac = Class.forName("com.lamslab.launcher.RoadAlerts$Alert");
        Constructor<?> ctor = ac.getDeclaredConstructor(int.class, int.class, int.class);
        ctor.setAccessible(true);

        Method prio = c.getDeclaredMethod("priority", int.class); prio.setAccessible(true);
        eq(prio.invoke(null, 2), 0, "CAM_SPEED highest priority");
        eq(prio.invoke(null, 3), 1, "CAM_PENALTY priority");
        eq(prio.invoke(null, 1), 4, "SPEED priority");
        eq(prio.invoke(null, 11), 8, "turn sign priority");

        Method pick = c.getDeclaredMethod("pick", List.class, int.class, int.class, boolean.class);
        pick.setAccessible(true);

        List<Object> all = Arrays.asList(
                ctor.newInstance(1, 550, 40),   // SPEED 40 @ 550m
                ctor.newInstance(3, 800, 60),   // CAM_PENALTY 60 @ 800m
                ctor.newInstance(11, 120, 0),   // NO_LEFT @ 120m
                ctor.newInstance(2, 300, 0),    // CAM_SPEED @ 300m
                ctor.newInstance(2, 500, 0),    // duplicate CAM_SPEED farther
                ctor.newInstance(0, 200, 0)     // UNKNOWN ignored
        );

        eq(pick.invoke(null, all, 2, 1000, false), "[2@300, 3@800/60]", "pick cameras first + dedup");
        eq(pick.invoke(null, all, 3, 600, false), "[2@300, 1@550/40]", "pick in range, no turn sign when not navigating");
        eq(pick.invoke(null, all, 3, 600, true), "[2@300, 1@550/40, 11@120]", "navigating shows turn sign");

        Method dt = c.getDeclaredMethod("distText", int.class); dt.setAccessible(true);
        eq(dt.invoke(null, 80), "80 m", "dist <100");
        eq(dt.invoke(null, 312), "300 m", "dist round 50");
        eq(dt.invoke(null, 1240), "1,2 km", "dist km");

        Method ol = c.getDeclaredMethod("overLevel", int.class, int.class, int.class); ol.setAccessible(true);
        eq(ol.invoke(null, 40, 30, 5), 1, "lim30 v40 yellow");
        eq(ol.invoke(null, 50, 30, 5), 2, "lim30 v50 red");
        eq(ol.invoke(null, 70, 60, 5), 2, "lim60 v70 red");
        eq(ol.invoke(null, 34, 30, 5), 0, "under tol");
        eq(ol.invoke(null, 45, 0, 5), 0, "no lim");
        eq(ol.invoke(null, 49, 40, 5), 1, "lim40 v49 yellow");
        eq(ol.invoke(null, 58, 50, 5), 2, "lim50 v58 red");

        Method lo = c.getDeclaredMethod("labelOf", int.class, int.class); lo.setAccessible(true);
        eq(lo.invoke(null, 5, 0), "Camera đèn đỏ", "labelOf CAM_TRAFFIC");
        eq(lo.invoke(null, 2, 60), "Camera tốc độ 60 km/h", "labelOf CAM_SPEED with limit");
        eq(lo.invoke(null, 8, 0), "Khu đông dân cư", "labelOf RES_IN");
        eq(lo.invoke(null, 20, 0), "Trạm thu phí", "labelOf TOLL");

        System.out.println(fail == 0 ? "RoadAlertsTest OK" : "RoadAlertsTest FAIL " + fail);
        if (fail > 0) System.exit(1);
    }
}
