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
        Button back = new Button(this);
        back.setText(R.string.action_back_home);
        back.setOnClickListener(v -> finish());
        content.addView(back);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        setContentView(scroll);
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
