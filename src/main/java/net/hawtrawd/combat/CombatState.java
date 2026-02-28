package net.hawtrawd.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public class CombatState {
    public PlayerClass playerClass = PlayerClass.NONE;
    public float stamina;
    public int comboCount;
    public int comboTimer;
    public long lastBlockTime = 0;
    public int parryStunTimer = 0;     // Counts down from 30 ticks (1.5 seconds)
    public float preParryStamina = 0f;
    public boolean isCustomBlocking = false;
    public int barrageTimer = 0; // Counts down from 60 ticks (3 seconds)
    public int specialCooldownTimer = 0; // NEW: Cooldown before you can use 'C' again
    public boolean isSlamming = false;
    public int slamTimer = 0;
    public int zoneTimer = 0;       // 120 seconds (2400 ticks)
    public int critState = 0;       // 0 = Normal, 1 = "Get Ready", 2 = "CLICK NOW!"
    public int critTimer = 0;       // Counts down the delays
    public int critTargetId = -1;   // Remembers who we are assassinating

    public CombatState(){
        this.playerClass = PlayerClass.NONE;
        this.stamina = 100.0f;
        this.comboCount = 0;
        this.comboTimer = 0;
        this.lastBlockTime = 0;
    }

    public CombatState(PlayerClass playerClass, float stamina, int comboCount, int comboTimer){
        this.playerClass = playerClass;
        this.stamina = stamina;
        this.comboTimer = comboTimer;
        this.comboCount = comboCount;
    }

    public static final Codec<CombatState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.FLOAT.optionalFieldOf("stamina", 100.0f).forGetter(state -> state.stamina),
            Codec.INT.optionalFieldOf("comboCount", 0).forGetter(state -> state.comboCount),
            Codec.INT.optionalFieldOf("comboTimer", 0).forGetter(state -> state.comboTimer),
            Codec.STRING.optionalFieldOf("playerClass", "NONE").forGetter(state -> state.playerClass.name())
    ).apply(instance, (stamina, comboCount, comboTimer, classString) -> {
        CombatState state = new CombatState();
        state.stamina = stamina;
        state.comboCount = comboCount;
        state.comboTimer = comboTimer;
        try {
            state.playerClass = PlayerClass.valueOf(classString);
        } catch (Exception e) {
            state.playerClass = PlayerClass.NONE;
        }
        return state;
    }));
}
