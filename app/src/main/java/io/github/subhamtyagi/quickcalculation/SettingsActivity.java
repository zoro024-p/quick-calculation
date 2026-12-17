package io.github.subhamtyagi.quickcalculation;

import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.SwitchPreferenceCompat;

import com.google.android.material.color.DynamicColors;

import java.util.Locale;

import io.github.subhamtyagi.quickcalculation.dialog.TimeDialog;
import io.github.subhamtyagi.quickcalculation.factory.WeaknessStore;
import io.github.subhamtyagi.quickcalculation.utils.SpUtil;

public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SpUtil.getInstance().init(this);
        DynamicColors.applyToActivityIfAvailable(this);
        setContentView(R.layout.settings_activity);
        SystemBarInsets.apply(this, findViewById(R.id.settings));

        if (savedInstanceState == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.settings, new SettingsFragment())
                    .commit();
        }

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    public static class SettingsFragment extends PreferenceFragmentCompat {

        @Override
        public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
            setPreferencesFromResource(R.xml.settings, rootKey);

            SwitchPreferenceCompat notification = findPreference(getString(R.string.pf_notification_switch));
            Preference time = findPreference(getString(R.string.pf_notification_time));
            Preference resetWeakness = findPreference("pf_reset_weakness");

            if (notification != null && time != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    notification.setOnPreferenceChangeListener((preference, newValue) -> {
                        boolean enabled = (boolean) newValue;
                        time.setVisible(enabled);
                        if (enabled) {
                            time.setSummary(String.format(Locale.getDefault(), "%02d:%02d",
                                    SpUtil.getInstance().getInt(getString(R.string.key_notification_hours)),
                                    SpUtil.getInstance().getInt(getString(R.string.key_notification_minutes))));
                        }
                        return true;
                    });
                    time.setOnPreferenceClickListener(preference -> {
                        new TimeDialog(requireContext()).show();
                        return true;
                    });
                } else {
                    notification.setVisible(false);
                    time.setVisible(false);
                }
            }

            if (resetWeakness != null) {
                resetWeakness.setOnPreferenceClickListener(preference -> {
                    new AlertDialog.Builder(requireContext())
                            .setTitle("Reset practice data?")
                            .setMessage("This clears all saved weak questions and evolving speed baselines. Your other app settings will not be affected.")
                            .setPositiveButton("Reset", (dialog, which) -> {
                                WeaknessStore.clearAll(requireContext());
                                Toast.makeText(requireContext(), "Practice data reset", Toast.LENGTH_SHORT).show();
                            })
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                    return true;
                });
            }
        }
    }
}
