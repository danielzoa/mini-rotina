package br.com.timerinfantil.activities;

import android.content.Context;
import android.widget.ImageView;
import br.com.timerinfantil.R;

enum Pet {
    PINGO(R.string.pet_pingo, R.drawable.pingo),
    LILAC(R.string.pet_lilac, R.drawable.pet_lilac),
    TIGER(R.string.pet_tiger, R.drawable.pet_tiger),
    LION(R.string.pet_lion, R.drawable.pet_lion),
    BLUE_WOLF(R.string.pet_blue_wolf, R.drawable.pet_blue_wolf),
    CARAMEL_WOLF(R.string.pet_caramel_wolf, R.drawable.pet_caramel_wolf);

    enum Mood {
        READY(R.string.pet_mood_ready),
        AFFECTION(R.string.pet_mood_affection),
        SAD(R.string.pet_mood_sad),
        SLEEPY(R.string.pet_mood_sleepy);

        final int label;
        Mood(int label) { this.label = label; }
    }

    final int label;
    final int portrait;

    Pet(int label, int portrait) {
        this.label = label;
        this.portrait = portrait;
    }

    static Pet selected(Context context) {
        String saved = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getString("pet", PINGO.name());
        for (Pet pet : values()) {
            if (pet.name().equals(saved)) return pet;
        }
        return PINGO;
    }

    void select(Context context) {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
                .putString("pet", name()).apply();
    }

    void show(ImageView image, Mood mood) {
        int art = portrait;
        if (this == PINGO) {
            switch (mood) {
                case AFFECTION: art = R.drawable.pingo_affection; break;
                case SAD: art = R.drawable.pingo_sad; break;
                case SLEEPY: art = R.drawable.pingo_sleep; break;
                default: break;
            }
        }
        image.setImageResource(art);
        Context context = image.getContext();
        image.setContentDescription(context.getString(R.string.pet_description,
                context.getString(label), context.getString(mood.label)));
    }
}
