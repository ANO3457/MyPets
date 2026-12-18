package com.mayk.sinek;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.client.gui.components.EditBox;

/** EditBox.setFilter was removed in 26.x: reject an edit by restoring the last accepted text. */
final class PetGuiCompat {
    private PetGuiCompat() {}

    static void filter(EditBox box, Predicate<String> accepts, Consumer<String> responder) {
        String[] accepted = {accepts.test(box.getValue()) ? box.getValue() : ""};
        box.setResponder(value -> {
            if (accepts.test(value)) {
                accepted[0] = value;
                responder.accept(value);
            } else if (!value.equals(accepted[0])) {
                box.setValue(accepted[0]);
            }
        });
    }
}
