package com.digitaldetox.app.test;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;

public class ConfigureActivity extends Activity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        for (int result : new int[]{RESULT_OK, RESULT_CANCELED}) {
            Button button = new Button(this);
            button.setText(result == RESULT_OK ? "확인" : "취소");
            button.setOnClickListener(view -> {
                setResult(result, getIntent());
                finish();
            });
            layout.addView(button);
        }
        setContentView(layout);
    }
}
