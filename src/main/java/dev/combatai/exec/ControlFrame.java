package dev.combatai.exec;

/**
 * Everything the bot "presses" for ONE game tick. Executors emit one frame per tick; a thin
 * platform layer (Fabric) applies it to the bot entity. selectSlot is -1 for "no change".
 * A bot can select a slot and attack in the same frame, so attribute swaps need no click skill.
 */
public record ControlFrame(LookTarget look, Double pitchOverride, boolean forward, boolean back, boolean left,
                           boolean right, boolean jump, boolean sneak, boolean sprint, boolean use,
                           boolean attack, boolean swapOffhand, int selectSlot, ChestAction chest, boolean glide) {

    public static final ControlFrame IDLE = builder().build();

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private LookTarget look = LookTarget.KEEP;
        private Double pitch;
        private boolean forward, back, left, right, jump, sneak, sprint, use, attack, swapOffhand;
        private int slot = -1;
        private ChestAction chest = ChestAction.NONE;
        private boolean glide;

        public Builder look(LookTarget l) { look = l; return this; }
        public Builder pitch(double degrees) { pitch = degrees; return this; }
        public Builder forward() { forward = true; return this; }
        public Builder back() { back = true; return this; }
        public Builder left() { left = true; return this; }
        public Builder right() { right = true; return this; }
        public Builder jump() { jump = true; return this; }
        public Builder sneak() { sneak = true; return this; }
        public Builder sprint() { sprint = true; return this; }
        public Builder use() { use = true; return this; }
        public Builder attack() { attack = true; return this; }
        public Builder swapOffhand() { swapOffhand = true; return this; }
        public Builder select(int s) { slot = s; return this; }
        public Builder chest(ChestAction c) { chest = c; return this; }
        /** Start elytra flight (the "press jump again in the air" action). */
        public Builder glide() { glide = true; return this; }
        public ControlFrame build() {
            return new ControlFrame(look, pitch, forward, back, left, right, jump, sneak, sprint, use, attack, swapOffhand, slot, chest, glide);
        }
    }
}
