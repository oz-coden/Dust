package com.oz_coden.dust.fabric.client;

import com.oz_coden.dust.client.ClientPolicy;
import com.oz_coden.dust.client.DetailPolicy.Frame;
import com.oz_coden.dust.client.DetailPolicy.Outline;
import com.oz_coden.dust.client.GearPolicy;
import com.oz_coden.dust.client.GearPolicy.Part;
import com.oz_coden.dust.client.GearPolicy.Subject;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Connection-only editor. Escape and disconnect discard the pending choices. */
final class DustOptionsScreen extends Screen {
    private final Consumer<ClientPolicy> apply;
    private final boolean japanese;
    private final GearPolicy gear;
    private Subject subject = Subject.SELF;
    private boolean equipment, frames, models, hide, borders, signs;
    private Frame detail;
    private Outline outline;
    private WorldOcclusion.Mode visibility;

    DustOptionsScreen(ClientPolicy draft, Consumer<ClientPolicy> apply) {
        super(Component.literal("Dust"));
        this.apply = apply;
        japanese = minecraft.getLanguageManager().getSelected().equals("ja_jp");
        frames = draft.frames();
        models = draft.cacheFrames();
        hide = draft.hideBorder();
        borders = draft.cacheBorder();
        signs = draft.signs();
        detail = draft.frameDetail();
        outline = draft.outline();
        visibility = WorldOcclusion.Mode.of(draft);
        gear = draft.gear();
    }

    private String label(String en, String ja) { return japanese ? ja : en; }
    private String flag(boolean value) { return value ? "ON" : "OFF"; }
    private <T extends Enum<T>> T next(T entry) {
        T[] values = entry.getDeclaringClass().getEnumConstants();
        return values[(entry.ordinal() + 1) % values.length];
    }

    private void control(int slot, Supplier<String> text, Runnable click) {
        int w = Math.min(155, (width - 18) / 2);
        int x = width / 2 + (slot % 2 == 0 ? -w - 2 : 2);
        int y = height / 2 - 68 + (slot / 2) * 23;
        addRenderableWidget(Button.builder(Component.literal(text.get()), button -> {
            click.run();
            if (minecraft.gui.screen() == this) button.setMessage(Component.literal(text.get()));
        }).bounds(x, y, w, 20).build());
    }

    @Override protected void init() {
        control(0, () -> label("Rendering", "描画"), () -> { equipment = false; rebuildWidgets(); });
        control(1, () -> label("Equipment", "装備"), () -> { equipment = true; rebuildWidgets(); });
        if (equipment) gearControls();
        else renderControls();
        control(10, () -> label("Cancel", "キャンセル"), this::onClose);
        control(11, () -> label("Apply", "適用"), () -> {
            apply.accept(new ClientPolicy(frames, models, hide, borders, detail, signs, outline,
                    visibility != WorldOcclusion.Mode.OFF, visibility.leaves, visibility.rest, visibility.groups, gear));
            onClose();
        });
    }

    private void renderControls() {
        control(2, () -> label("Frame ", "額縁 ") + detail, () -> detail = next(detail));
        control(3, () -> label("Hide border ", "中身だけ ") + flag(hide), () -> hide = !hide);
        control(4, () -> label("Cache borders ", "枠の再利用 ") + flag(borders), () -> borders = !borders);
        control(5, () -> label("Cache items ", "中身の再利用 ") + flag(models), () -> models = !models);
        control(6, () -> label("Reduce items ", "遠くの中身を省略 ") + flag(frames), () -> frames = !frames);
        control(7, () -> label("Reduce text ", "遠くの文字を省略 ") + flag(signs), () -> signs = !signs);
        control(8, () -> label("Outline ", "縁取り ") + outline, () -> outline = next(outline));
        control(9, () -> label("Cull ", "遮蔽 ") + visibility, () -> visibility = next(visibility));
    }

    private void gearControls() {
        String[] subjects = japanese ? new String[]{"自分", "他のプレイヤー", "人型Mob", "防具立て"}
                : new String[]{"Self", "Other players", "Humanoid mobs", "Armor stands"};
        String[] parts = japanese ? new String[]{"防具", "輝き", "装飾", "手持ち", "エリトラ"}
                : new String[]{"Armor", "Glint", "Trim", "Hands", "Elytra"};
        String[] states = japanese ? new String[]{"表示", "近距離のみ", "非表示"}
                : new String[]{"Show", "Near", "Hide"};
        control(2, () -> label("Target ", "対象 ") + subjects[subject.ordinal()], () -> {
            subject = next(subject);
            rebuildWidgets();
        });
        for (var part : Part.values()) {
            control(3 + part.ordinal(), () -> parts[part.ordinal()] + " " + states[gear.display(subject, part).ordinal()],
                    () -> gear.set(subject, part, next(gear.display(subject, part))));
        }
    }

    @Override public void extractRenderState(GuiGraphicsExtractor out) {
        super.extractRenderState(out);
        String name = equipment ? label("Equipment", "装備") : label("Rendering", "描画");
        out.centeredText(font, "Dust  /  " + name, width / 2, height / 2 - 83, 0xffffffff);
        String tip = equipment ? label("Near = up to 16 blocks", "近距離は16ブロック以内")
                : label("Hide border keeps contents visible", "中身だけの表示は遠距離の省略より優先");
        if (height >= 196) out.centeredText(font, tip, width / 2, height / 2 + 71, 0xffadeacf);
        out.centeredText(font, label("This connection only", "この接続中のみ有効"),
                width / 2, height / 2 + (height >= 196 ? 84 : 71), 0xffeeeeee);
    }
}
