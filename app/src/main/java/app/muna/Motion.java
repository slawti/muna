package app.muna;

import android.os.Build;
import android.view.View;

final class Motion {
    static void preferHighRate(View view) {
        // Android counts the view's vote while it draws, leaving idle refresh to the system.
        if (Build.VERSION.SDK_INT >= 35) {
            view.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);
            assert view.getRequestedFrameRate() == View.REQUESTED_FRAME_RATE_CATEGORY_HIGH;
        }
    }
}
