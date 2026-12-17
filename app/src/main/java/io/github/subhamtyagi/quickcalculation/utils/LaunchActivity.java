package io.github.subhamtyagi.quickcalculation;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.AdapterView;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.color.DynamicColors;

import io.github.subhamtyagi.quickcalculation.utils.CrashUtils;
import io.github.subhamtyagi.quickcalculation.utils.SpUtil;
import io.github.subhamtyagi.quickcalculation.utils.Utils;

public class LaunchActivity extends AppCompatActivity {

    static final String EXTRA_KEYBOARD_MODE = "KEYBOARD_MODE";
    private static final String PREF_KEYBOARD_MODE = "PREF_KEYBOARD_MODE";

    // Index = position in R.array.operations / R.array.timer.
    private static final String[] OPERATIONS_BY_POSITION = {
            Utils.SUM, Utils.SUBSTRACT, Utils.MULTIPLICATION, Utils.DIVISION,
            Utils.SUM_SERIES, Utils.SIMPLIFICATION, Utils.SIMPLIFICATION_ADVANCE, Utils.MIX
    };
    private static final String[] TIMERS_BY_POSITION = {"30", "45", "60", "90", "120", "300", "600", "-1"};

    private String operationName = Utils.MIX;
    private String timer = "30";
    private EditText lower1, lower2, upper1, upper2;
    private CompoundButton keyboardModeSwitch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        new CrashUtils(getApplicationContext(), "");
        SpUtil.getInstance().init(this);
        DynamicColors.applyToActivityIfAvailable(this);
        setContentView(R.layout.activity_launch);
        SystemBarInsets.apply(this, findViewById(R.id.launch_root));

        lower1 = findViewById(R.id.et_range1_lower);
        lower2 = findViewById(R.id.et_range2_lower);
        upper1 = findViewById(R.id.et_range1_upper);
        upper2 = findViewById(R.id.et_range2_upper);
        keyboardModeSwitch = findViewById(R.id.switch_keyboard_mode);

        SpUtil prefs = SpUtil.getInstance();
        lower1.setText(prefs.getString(Utils.LOWER_1, "11"));
        lower2.setText(prefs.getString(Utils.LOWER_2, "11"));
        upper1.setText(prefs.getString(Utils.UPPER_1, "99"));
        upper2.setText(prefs.getString(Utils.UPPER_2, "99"));
        keyboardModeSwitch.setChecked(prefs.getBoolean(PREF_KEYBOARD_MODE, false));

        // The spinner entries come from android:entries in activity_launch.xml.
        Spinner operationsSpinner = findViewById(R.id.spinner_operator);
        operationsSpinner.setOnItemSelectedListener(new PositionListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                operationName = position < OPERATIONS_BY_POSITION.length
                        ? OPERATIONS_BY_POSITION[position] : Utils.MIX;
            }
        });

        Spinner timerSpinner = findViewById(R.id.spinner_timer);
        timerSpinner.setOnItemSelectedListener(new PositionListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position < TIMERS_BY_POSITION.length) {
                    timer = TIMERS_BY_POSITION[position];
                }
            }
        });

        findViewById(R.id.btn_start).setOnClickListener(view -> startQuiz());
    }

    private void startQuiz() {
        // Focus the first empty field, in on-screen order.
        for (EditText field : new EditText[]{lower1, upper1, lower2, upper2}) {
            if (field.getText().length() == 0) {
                field.requestFocus();
                return;
            }
        }

        int l1, u1, l2, u2;
        try {
            l1 = Integer.parseInt(lower1.getText().toString());
            u1 = Integer.parseInt(upper1.getText().toString());
            l2 = Integer.parseInt(lower2.getText().toString());
            u2 = Integer.parseInt(upper2.getText().toString());
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Number is too large!", Toast.LENGTH_SHORT).show();
            return;
        }

        if (u1 < l1 || u2 < l2) {
            (u2 < l2 ? upper2 : upper1).requestFocus();
            Toast.makeText(this, R.string.upper_value_must_be_greater, Toast.LENGTH_SHORT).show();
            return;
        }

        boolean keyboardMode = keyboardModeSwitch.isChecked();
        SpUtil prefs = SpUtil.getInstance();
        prefs.putString(Utils.LOWER_1, String.valueOf(l1));
        prefs.putString(Utils.LOWER_2, String.valueOf(l2));
        prefs.putString(Utils.UPPER_1, String.valueOf(u1));
        prefs.putString(Utils.UPPER_2, String.valueOf(u2));
        prefs.putBoolean(PREF_KEYBOARD_MODE, keyboardMode);

        Intent intent = new Intent(this, QuizActivity.class)
                .putExtra(Utils.OPERATIONS, operationName)
                .putExtra(Utils.TIME, timer)
                .putExtra(EXTRA_KEYBOARD_MODE, keyboardMode)
                .putExtra(Utils.LOWER_1, l1)
                .putExtra(Utils.LOWER_2, l2)
                .putExtra(Utils.UPPER_1, u1)
                .putExtra(Utils.UPPER_2, u2);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private abstract static class PositionListener implements AdapterView.OnItemSelectedListener {
        @Override
        public void onNothingSelected(AdapterView<?> parent) {
        }
    }

    // Kept because AndroidManifest.xml registers it and other classes may reference it.
    public static class AlarmReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
        }
    }
}
