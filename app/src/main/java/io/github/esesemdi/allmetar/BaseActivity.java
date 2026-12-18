package io.github.esesemdi.allmetar;

import android.app.Activity;
import android.os.Bundle;

/** What every screen does first: take on the look (dark or light) the user chose. */
abstract class BaseActivity extends Activity {
    private boolean builtLight;

    @Override
    protected void onCreate(Bundle state) {
        Ui.theme(this);
        builtLight = Ui.light;
        super.onCreate(state);
        Ui.bars(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // the look was changed while this screen waited underneath: build it again
        if (builtLight != Ui.isLight(this)) {
            recreate();
        }
    }
}
