package br.com.timerinfantil.activities;

import android.os.Bundle;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import br.com.timerinfantil.R;
import br.com.timerinfantil.link.AlarmReceiver;
import br.com.timerinfantil.link.LinkStore;
import br.com.timerinfantil.link.SyncJob;
import br.com.timerinfantil.rewards.RoutineStore;
import java.util.List;

/** A small local editor; saves the entire draft only when the parent taps Save. */
public class ParentsActivity extends LocalizedActivity {
    private RoutineStore store;
    private List<Integer> order;
    private final EditText[] durations = new EditText[6];
    private final int[] labels = {R.string.activity_brush_teeth, R.string.activity_school,
        R.string.activity_clean_room, R.string.activity_homework, R.string.activity_reading, R.string.activity_sleep};
    private LinearLayout rows;
    private LinearLayout linkBox;
    private boolean showingLink;
    private TextView unlinkNotice;
    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener linkChanges = (prefs, key) -> {
        if (key == null || "token".equals(key) || "child".equals(key) || "alarms".equals(key)) renderLink();
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new RoutineStore(this);
        order = store.order();
        if (state != null) {
            java.util.ArrayList<Integer> draft = state.getIntegerArrayList("order");
            if (draft != null) order = draft;
        }
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        content.setBackgroundColor(getColor(R.color.background_soft));
        TextView title = new TextView(this);
        title.setText(R.string.parents);
        title.setTextSize(26);
        title.setTextColor(getColor(R.color.text_primary));
        content.addView(title);
        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < durations.length; i++) {
            durations[i] = new EditText(this);
            durations[i].setInputType(InputType.TYPE_CLASS_NUMBER);
            durations[i].setTextColor(getColor(R.color.text_primary));
            durations[i].setText(state == null ? String.valueOf(store.minutes(i)) : state.getString("minutes_" + i));
            durations[i].setHint(R.string.minutes_label);
            durations[i].setContentDescription(getString(labels[i]) + ". " + getString(R.string.minutes_label));
            EditText input = durations[i];
            input.addTextChangedListener(new android.text.TextWatcher() {
                @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) { }
                @Override public void onTextChanged(CharSequence text, int start, int before, int count) { input.setError(null); }
                @Override public void afterTextChanged(android.text.Editable text) { }
            });
        }
        renderRows();
        content.addView(rows);
        Button save = new Button(this);
        save.setText(R.string.save);
        save.setOnClickListener(v -> save());
        content.addView(save);
        linkBox = new LinearLayout(this);
        linkBox.setOrientation(LinearLayout.VERTICAL);
        linkBox.setPadding(0, padding, 0, padding);
        content.addView(linkBox);
        Button back = new Button(this);
        back.setText(R.string.action_back_home);
        back.setOnClickListener(v -> finish());
        content.addView(back);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        setContentView(scroll);
    }

    @Override protected void onResume() {
        super.onResume();
        LinkStore activeLink = new LinkStore(this);
        if (activeLink.linked() && !isAllowed(activeLink)) {
            finish();
            return;
        }
        // Volta das configurações com a permissão de avisos possivelmente alterada.
        LinkStore link = new LinkStore(this);
        link.listen(linkChanges, true);
        getSharedPreferences("unlink", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(unlinkChanges);
        if (linkBox.getChildCount() == 0 || link.linked() || showingLink) renderLink();
        if (link.linked()) SyncJob.now(this);
        else if (!getSharedPreferences("unlink", MODE_PRIVATE).getAll().isEmpty()) renderLink();
    }

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener unlinkChanges = (prefs, key) -> {
        if (prefs.getAll().isEmpty() && unlinkNotice != null) unlinkNotice.setVisibility(android.view.View.GONE);
    };
    @Override protected void onPause() {
        getSharedPreferences("unlink", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(unlinkChanges);
        new LinkStore(this).listen(linkChanges, false);
        super.onPause();
    }

    private TextView linkText(int size, String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(getColor(R.color.text_primary));
        linkBox.addView(view);
        return view;
    }
    private Button linkButton(int label, android.view.View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(action);
        linkBox.addView(button);
        return button;
    }

    /** Conexão com o Pet Hour Parents: código de uso único, sem conta nem e-mail. */
    private boolean isAllowed(LinkStore link) {
        return link.generation().equals(getIntent().getStringExtra(br.com.timerinfantil.link.AlarmReceiver.LINK))
                && android.os.SystemClock.elapsedRealtime() < getIntent().getLongExtra("settings_until", 0L);
    }

    private void renderLink() {
        LinkStore link = new LinkStore(this);
        showingLink = link.linked();
        linkBox.removeAllViews();
        linkText(22, getString(R.string.link_title));
        if (link.linked()) {
            if (!isAllowed(link)) return;
            linkText(17, getString(R.string.link_on, link.child(), link.alarms().length()));
            if (!AlarmReceiver.canNotify(this)) {
                linkText(17, getString(R.string.link_muted));
                linkButton(R.string.link_allow, v -> startActivity(
                        new android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", getPackageName(), null))));
            }
            linkButton(R.string.family_number, v -> { if (isAllowed(link)) editPhone(); else finish(); });
            linkButton(R.string.link_disconnect, v -> new android.app.AlertDialog.Builder(this)
                    .setMessage(R.string.family_disconnect)
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.link_disconnect, (d, which) -> {
                        if (!isAllowed(link)) { finish(); return; }
                        SyncJob.disconnect(this);
                        renderLink();
                    }).show());
            return;
        }
        linkText(17, getString(R.string.link_help));
        if (!getSharedPreferences("unlink", MODE_PRIVATE).getAll().isEmpty()) unlinkNotice = linkText(16, getString(R.string.family_unlink));
        EditText code = new EditText(this);
        code.setId(R.id.linkCode);
        code.setHint(R.string.link_code);
        code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setTextColor(getColor(R.color.text_primary));
        linkBox.addView(code);
        Button connect = linkButton(R.string.link_connect, null);
        connect.setId(R.id.linkConnect);
        connect.setOnClickListener(v -> {
            connect.setEnabled(false);
            SyncJob.connect(this, code.getText().toString(), error -> {
                if (isDestroyed()) return;
                connect.setEnabled(true);
                // A conexão pode ter dado certo e só a primeira busca falhado; o job tenta de novo.
                if (new LinkStore(this).linked()) {
                    SyncJob.now(this);
                    SyncJob.periodic(this);
                    renderLink();
                    if (android.os.Build.VERSION.SDK_INT >= 33) {
                        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
                    } else {
                        finish();
                    }
                } else code.setError(error == null || error.isEmpty() ? getString(R.string.link_offline) : error);
            });
        });
    }

    /** O número fica apenas neste aparelho e é apagado ao desligar o vínculo. */
    private void editPhone() {
        android.content.SharedPreferences prefs = getSharedPreferences("link", MODE_PRIVATE);
        String owner = new LinkStore(this).generation();
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_PHONE);
        input.setText(prefs.getString("phone", ""));
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.family_number).setMessage(R.string.family_number_help).setView(input)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save, null).show();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String phone = input.getText().toString().replaceAll("[ ()-]", "");
            if (!phone.isEmpty() && !phone.matches("[+]?[0-9]{8,15}")) { input.setError(getString(R.string.family_number_error)); return; }
            if (isAllowed(new LinkStore(this)) && owner.equals(new LinkStore(this).generation())) prefs.edit().putString("phone", phone).apply();
            dialog.dismiss();
        });
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 1) finish();
    }

    private void renderRows() {
        // Detach inputs first so reordering preserves unsaved text and validation errors.
        for (EditText input : durations) {
            if (input.getParent() != null) ((LinearLayout) input.getParent()).removeView(input);
        }
        rows.removeAllViews();
        for (int position = 0; position < order.size(); position++) {
            int index = order.get(position);
            final int current = position;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this);
            name.setText(getString(labels[index]) + " — " + getString(R.string.minutes_label));
            name.setTextSize(20);
            name.setTextColor(getColor(R.color.text_primary));
            row.addView(name);
            row.addView(durations[index]);
            LinearLayout actions = new LinearLayout(this);
            Button up = new Button(this);
            up.setText(R.string.move_up);
            up.setAllCaps(false);
            up.setEnabled(position > 0);
            up.setOnClickListener(v -> { java.util.Collections.swap(order, current, current - 1); renderRows(); });
            actions.addView(up, new LinearLayout.LayoutParams(0, -2, 1));
            Button down = new Button(this);
            down.setText(R.string.move_down);
            down.setAllCaps(false);
            down.setEnabled(position < order.size() - 1);
            down.setOnClickListener(v -> { java.util.Collections.swap(order, current, current + 1); renderRows(); });
            actions.addView(down, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(actions);
            rows.addView(row);
        }
    }

    private void save() {
        LinkStore link = new LinkStore(this);
        if (link.linked() && !isAllowed(link)) { finish(); return; }
        int[] minutes = new int[durations.length];
        for (int i = 0; i < durations.length; i++) {
            try { minutes[i] = Integer.parseInt(durations[i].getText().toString()); }
            catch (NumberFormatException ignored) { minutes[i] = 0; }
            if (minutes[i] < 1 || minutes[i] > 120) {
                durations[i].setError(getString(R.string.invalid_minutes));
                durations[i].requestFocus();
                return;
            }
        }
        if (store.save(order, minutes)) {
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show();
            finish();
        } else Toast.makeText(this, R.string.save_error, Toast.LENGTH_LONG).show();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putIntegerArrayList("order", new java.util.ArrayList<>(order));
        for (int i = 0; i < durations.length; i++) state.putString("minutes_" + i, durations[i].getText().toString());
    }
}
