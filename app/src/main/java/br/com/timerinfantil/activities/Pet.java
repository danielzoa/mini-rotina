package br.com.timerinfantil.activities;

import android.content.Context;
import android.widget.ImageView;
import br.com.timerinfantil.R;

enum Pet {
    PINGO(R.string.pet_pingo, R.drawable.pingo,
            R.drawable.pingo_affection, R.drawable.pingo_sad, R.drawable.pingo_sleep),
    LILAC(R.string.pet_lilac, R.drawable.pet_lilac,
            R.drawable.pet_lilac_affection, R.drawable.pet_lilac_sad, R.drawable.pet_lilac_sleep),
    TIGER(R.string.pet_tiger, R.drawable.pet_tiger,
            R.drawable.pet_tiger_affection, R.drawable.pet_tiger_sad, R.drawable.pet_tiger_sleep),
    LION(R.string.pet_lion, R.drawable.pet_lion,
            R.drawable.pet_lion_affection, R.drawable.pet_lion_sad, R.drawable.pet_lion_sleep),
    BLUE_WOLF(R.string.pet_blue_wolf, R.drawable.pet_blue_wolf,
            R.drawable.pet_blue_wolf_affection, R.drawable.pet_blue_wolf_sad, R.drawable.pet_blue_wolf_sleep),
    CARAMEL_WOLF(R.string.pet_caramel_wolf, R.drawable.pet_caramel_wolf,
            R.drawable.pet_caramel_wolf_affection, R.drawable.pet_caramel_wolf_sad, R.drawable.pet_caramel_wolf_sleep);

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

    private final int affection, sad, sleep;

    Pet(int label, int portrait, int affection, int sad, int sleep) {
        this.affection = affection;
        this.sad = sad;
        this.sleep = sleep;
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
        int art;
        switch (mood) {
            case AFFECTION: art = affection; break;
            case SAD: art = sad; break;
            case SLEEPY: art = sleep; break;
            default: art = portrait;
        }
        image.setImageResource(art);
        Context context = image.getContext();
        image.setContentDescription(context.getString(R.string.pet_description,
                context.getString(label), context.getString(mood.label)));
    }
}
