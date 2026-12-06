function range(first, last) {
  const out = [];
  for (let i = first; i <= last; i++) out.push(i);
  return out;
}

function round2(n) {
  return Math.round((Number(n) || 0) * 100) / 100;
}

// Moi VFX tren nhan vat deu co toa do doc lap 100% tinh tu tam nhan vat ('body'), KHONG phu thuoc vao nhau.
const DEFAULT_SKILL_PROFILES = {
  1: { category: 'melee', prepareClip: 'melee_1', releaseClip: 'melee_1', prepareFps: 32, releaseFps: 32, chargeDuration: 0, recoveryDuration: 0.28, chargeSound: '', releaseSound: '', impactSound: '', handOffsetX: 0.45, handOffsetY: 0.0, impact: [[828, 832, 1.0, '#FFFFFF', 0.30, 0.20, 20, 0.25]] },
  2: { category: 'beam', prepareClip: 'kamejoko_prepare', releaseClip: 'kamejoko_throw', chargeDuration: 1.1, recoveryDuration: 0.95, chargeSound: 'common_charging_up', releaseSound: 'char_kamejoko', impactSound: 'common_boom', handOffsetX: 0.48, handOffsetY: -0.02, ballX: -0.24, ballY: -0.04, muzzleX: 0.46, muzzleY: -0.02, aura: [153, 156], ball: [197, 201], muzzle: [197, 201], beamEffectId: 1, beamColorHex: '#0DB3FF', arcColorHex: '#FFF2A6', beamWidth: 0.46, beamLifetime: 0.85, impact: [[197, 201, 2.4, '#FFFFFF'], [202, 206, 2.4, '#FFFFFF']] },
  3: { category: 'control', prepareClip: 'taiyoken', releaseClip: 'taiyoken', chargeDuration: 0.45, recoveryDuration: 0.45, effectDurationSec: 5, durationPerLevelSec: 0.5, chargeSound: 'common_charging_up', releaseSound: 'char_taiyoken', aura: [49, 51], impact: [[1259, 1262, 5.0, '#FFFBE0']] },
  4: { category: 'control', prepareClip: 'god_bind_1', releaseClip: 'god_bind_2', chargeDuration: 0.65, recoveryDuration: 0.45, effectDurationSec: 7, durationPerLevelSec: 0.6, chargeSound: 'common_charging_up', releaseSound: 'char_god_bind', aura: [129, 132], impact: [[211, 215, 3.0, '#FF70A6']] },
  5: { category: 'projectile', prepareClip: 'kienzan_prepare', releaseClip: 'kienzan_throw', chargeDuration: 1.0, recoveryDuration: 0.45, chargeSound: 'char_kienzan_prepare', releaseSound: 'char_kienzan_throw', handOffsetX: 0.35, handOffsetY: 0.35, ballX: 0.05, ballY: 0.95, muzzleX: 0.35, muzzleY: 0.35, aura: [129, 132], ball: [120, 124], projectileEffectId: 2, projectileSpeed: 17, projectileScale: 0.65, impact: [[125, 128, 2.1, '#FFFFFF'], [52, 55, 1.5, '#FFFFFF']] },
  6: { category: 'buff', prepareClip: 'kaioken', releaseClip: 'kaioken', chargeDuration: 1.2, recoveryDuration: 0.45, effectDurationSec: 45, durationPerLevelSec: 5, attackMultiplier: 1.4, chargeSound: 'common_charging_up', releaseSound: 'char_kaioken_charge', aura: [15, 18] },
  7: { category: 'transform', prepareClip: 'transform_monkey', releaseClip: 'transform_monkey', chargeDuration: 1.5, recoveryDuration: 0.45, effectDurationSec: 60, durationPerLevelSec: 25, kiDrainPercentPerSec: 0, attackMultiplier: 1.45, hpMultiplier: 1.4, chargeSound: 'common_charging_up', releaseSound: 'char_giantify', aura: [129, 132], transformSetId: 201, transformScale: 2.0, transformDuration: 180 },
  8: { category: 'beam', prepareClip: 'galick_ho_prepare', releaseClip: 'galick_ho', chargeDuration: 1.05, recoveryDuration: 0.9, chargeSound: 'common_charging_up', releaseSound: 'char_galick_ho', impactSound: 'common_boom', handOffsetX: 0.48, handOffsetY: -0.02, ballX: -0.26, ballY: 0.04, muzzleX: 0.46, muzzleY: -0.02, aura: [180, 181], ball: [98, 102], muzzle: [98, 102], beamEffectId: 3, beamColorHex: '#9E1FFF', arcColorHex: '#E6B3FF', beamWidth: 0.46, beamLifetime: 0.85, impact: [[103, 107, 2.2, '#FFFFFF'], [84, 89, 1.8, '#FFFFFF']] },
  9: { category: 'projectile', prepareClip: 'genki_dama_prepare', releaseClip: 'genki_dama_throw', chargeDuration: 2.6, recoveryDuration: 0.45, chargeSound: 'char_genki_dama_charge', releaseSound: 'char_genki_dama_blast', impactSound: 'common_boom', handOffsetX: 0.0, handOffsetY: 2.35, ballX: 0.0, ballY: 2.35, muzzleX: 0.35, muzzleY: 0.35, aura: [153, 156], ball: [10, 13], ballHeight: 3.2, projectileEffectId: 4, projectileSpeed: 8, projectileScale: 1.2, impact: [[197, 201, 5.0, '#FFFFFF'], [202, 206, 5.0, '#FFFFFF']] },
  10: { category: 'beam', prepareClip: 'final_flash_prepare', releaseClip: 'final_flash', chargeDuration: 1.35, recoveryDuration: 0.9, chargeSound: 'common_charging_up', releaseSound: 'char_final_flash', impactSound: 'common_boom', handOffsetX: 0.48, handOffsetY: 0.04, ballX: 0.0, ballY: 0.08, muzzleX: 0.46, muzzleY: 0.04, aura: [129, 132], ball: [1206, 1210], muzzle: [1259, 1262], beamEffectId: 5, beamColorHex: '#FFA30A', arcColorHex: '#FFF2A6', beamWidth: 0.48, beamLifetime: 0.85, impact: [[108, 112, 2.2, '#FFFFFF'], [11958, 11977, 2.6, '#FFFFFF']] },
  11: { category: 'projectile', prepareClip: 'big_bang_attack_prepare', releaseClip: 'big_bang_attack_throw', chargeDuration: 0.9, recoveryDuration: 0.45, chargeSound: 'common_charging_up', releaseSound: 'char_big_bang_attack', impactSound: 'common_boom', handOffsetX: 0.48, handOffsetY: 0.05, ballX: 0.45, ballY: 0.05, muzzleX: 0.48, muzzleY: 0.05, aura: [129, 132], ball: [1206, 1210], muzzle: [1259, 1262], projectileEffectId: 6, projectileSpeed: 13, projectileScale: 0.55, impact: [[108, 112, 2.2, '#FFFFFF'], [11958, 11977, 3.5, '#FFFFFF']] },
  12: { category: 'aoe', prepareClip: 'final_explosion_prepare', releaseClip: 'final_explosion', chargeDuration: 2.0, recoveryDuration: 0.45, chargeSound: 'char_final_explosion_charge', releaseSound: 'char_final_explosion_blast', ballX: 0, ballY: 0.05, aura: [129, 132], ball: [762, 766], impact: [[425, 427, 6.0, '#FFFFFF'], [11958, 11977, 8.0, '#FFFFFF']] },
  13: { category: 'projectile', prepareClip: 'atomic_blast_prepare_1', releaseClip: 'atomic_blast_throw_1', chargeDuration: 0.65, recoveryDuration: 0.9, chargeSound: 'char_atomic_blast_prepare', releaseSound: 'char_atomic_blast_throw_1', impactSound: 'common_boom', handOffsetX: 0.46, handOffsetY: 0.05, ballX: 0.44, ballY: 0.05, aura: [129, 132], ball: [1206, 1210], projectileEffectId: 7, projectileSpeed: 19, projectileScale: 0.45, impact: [[108, 112, 2.2, '#FFFFFF'], [11958, 11977, 2.4, '#FFFFFF']] },
  14: { category: 'beam', prepareClip: 'masenko_prepare', releaseClip: 'masenko_throw', chargeDuration: 0.9, recoveryDuration: 0.95, chargeSound: 'common_charging_up', releaseSound: 'char_masenko', impactSound: 'common_boom', handOffsetX: 0.46, handOffsetY: 0.05, ballX: 0.12, ballY: 0.56, muzzleX: 0.46, muzzleY: 0.05, aura: [145, 148], ball: [1206, 1210], muzzle: [1259, 1262], beamEffectId: 8, beamColorHex: '#FFA30A', arcColorHex: '#FFF2A6', beamWidth: 0.46, beamLifetime: 0.85, impact: [[108, 112, 2.2, '#FFFFFF'], [11958, 11977, 2.4, '#FFFFFF']] },
  15: { category: 'projectile', prepareClip: 'multi_ki_blast', releaseClip: 'multi_ki_blast', chargeDuration: 0.7, recoveryDuration: 0.45, pulses: 7, pulseInterval: 0.16, chargeSound: 'common_charging_up', releaseSound: 'char_multi_ki_blast_throw', handOffsetX: 0.45, handOffsetY: 0.05, aura: [129, 132], projectileEffectId: 9, projectileSpeed: 17, projectileScale: 0.4, impact: [[108, 112, 2.0, '#FFFFFF']] },
  16: { category: 'buff', prepareClip: 'shield', releaseClip: 'shield', chargeDuration: 0.7, recoveryDuration: 0.45, effectDurationSec: 30, durationPerLevelSec: 5, chargeSound: 'common_charging_up', releaseSound: 'char_energy_shield', aura: [157, 160] },
  17: { category: 'projectile', prepareClip: 'ki_blast_prepare', releaseClip: 'ki_blast_throw', chargeDuration: 0.55, recoveryDuration: 0.45, chargeSound: 'common_charging_up', releaseSound: 'char_ki_blast', handOffsetX: 0.46, handOffsetY: 0.04, ballX: 0.42, ballY: 0.04, aura: [145, 148], ball: [1206, 1210], projectileEffectId: 10, projectileSpeed: 17, projectileScale: 0.4, impact: [[108, 112, 2.0, '#FFFFFF']] },
  18: { category: 'heal', prepareClip: 'healing', releaseClip: 'healing', chargeDuration: 0.8, recoveryDuration: 0.45, chargeSound: 'char_healing', releaseSound: 'char_healed', aura: [157, 160], impact: [[202, 206, 2.4, '#FFFFFF']] },
  19: { category: 'aoe', prepareClip: 'demon_wave_prepare', releaseClip: 'demon_wave', chargeDuration: 1.3, recoveryDuration: 0.45, chargeSound: 'char_demon_wave_charge', releaseSound: 'char_demon_wave_blast', aura: [180, 181], impact: [[103, 107, 9.0, '#FFFFFF'], [11958, 11977, 7.0, '#CC80FF']] },
  20: { category: 'projectile', prepareClip: 'multiple_explosion', releaseClip: 'multiple_explosion', chargeDuration: 0.8, recoveryDuration: 0.45, pulses: 18, pulseInterval: 0.16, chargeSound: 'common_charging_up', releaseSound: 'char_multiple_explosion', handOffsetX: 0.45, handOffsetY: 0.05, aura: [129, 132], projectileEffectId: 11, projectileSpeed: 17, projectileScale: 0.4, impact: [[108, 112, 2.0, '#FFFFFF']] },
  21: { category: 'heal', prepareClip: 'energy_recovery', releaseClip: 'energy_recovery', chargeDuration: 0.4, recoveryDuration: 0.45, pulses: 5, pulseInterval: 1.0, chargeSound: 'common_charging_up', releaseSound: 'char_energy_recovery', aura: [157, 160] },
  22: { category: 'beam', prepareClip: 'makankosappo_prepare', releaseClip: 'makankosappo', chargeDuration: 1.4, recoveryDuration: 0.95, chargeSound: 'common_charging_up', releaseSound: 'char_makankosappo', handOffsetX: 0.46, handOffsetY: 0.12, ballX: 0.18, ballY: 0.42, aura: [129, 132], ball: [1206, 1210], beamEffectId: 5, beamColorHex: '#FFA30A', arcColorHex: '#FFF2A6', beamWidth: 0.22, beamLifetime: 0.85, impact: [[108, 112, 2.2, '#FFFFFF'], [11958, 11977, 2.4, '#FFFFFF']] },
  23: { category: 'projectile', prepareClip: 'lien_hoan_chuong_prepare_1', releaseClip: 'lien_hoan_chuong_throw_1', chargeDuration: 0.65, recoveryDuration: 0.45, pulses: 10, pulseInterval: 0.16, chargeSound: 'common_charging_up', releaseSound: 'char_consecutive_energy_blast', handOffsetX: 0.45, handOffsetY: 0.05, aura: [129, 132], projectileEffectId: 12, projectileSpeed: 17, projectileScale: 0.4, impact: [[108, 112, 2.0, '#FFFFFF']] },
  24: { category: 'transform', prepareClip: 'transform_to_huge', releaseClip: 'transform_to_huge', chargeDuration: 1.4, recoveryDuration: 0.45, effectDurationSec: 55, durationPerLevelSec: 25, kiDrainPercentPerSec: 0, attackMultiplier: 1.35, hpMultiplier: 1.5, kiMultiplier: 1.5, chargeSound: 'common_charging_up', releaseSound: 'char_giantify', aura: [157, 160], transformSetId: 62, transformScale: 2.0, transformDuration: 150 },
  25: { category: 'beam', prepareClip: 'eyes_laser', releaseClip: 'eyes_laser', chargeDuration: 0.6, recoveryDuration: 0.5, pulses: 12, pulseInterval: 0.5, chargeSound: 'common_charging_up', releaseSound: 'char_laze', handOffsetX: 0.3, handOffsetY: 0.52, aura: [15, 18], beamEffectId: 5, beamColorHex: '#FF0D26', arcColorHex: '#FF99A8', beamWidth: 0.1, beamLifetime: 0.48, headScale: 0.14 },
  26: { category: 'projectile', prepareClip: 'burning_attack_prepare', releaseClip: 'burning_attack_throw', chargeDuration: 1.0, recoveryDuration: 0.45, chargeSound: 'common_charging_up', releaseSound: 'char_ki_blast', handOffsetX: 0.46, handOffsetY: 0.05, ballX: 0.42, ballY: 0.05, aura: [145, 148], ball: [1206, 1210], projectileEffectId: 13, projectileSpeed: 17, projectileScale: 0.45, impact: [[108, 112, 2.2, '#FFFFFF'], [11958, 11977, 2.4, '#FFFFFF']] },
  27: { category: 'teleport', prepareClip: 'god_bind_1', releaseClip: 'god_bind_2', chargeDuration: 0.25, recoveryDuration: 0.45, effectDurationSec: 20, durationPerLevelSec: 3, chargeSound: 'common_charging_up', releaseSound: 'char_dash', aura: [49, 51] },
  28: { category: 'transform', prepareClip: 'energy_recovery', releaseClip: 'energy_recovery', chargeDuration: 1.5, recoveryDuration: 0.45, kiDrainPercentPerSec: 1.6, attackMultiplier: 1.6, speedMultiplier: 1.55, chargeSound: 'common_charging_up', releaseSound: 'char_energy_recovery', aura: [153, 156], transformSetId: 7, transformScale: 1.0, transformDuration: 9999 },
  29: { category: 'transform', prepareClip: 'energy_recovery', releaseClip: 'energy_recovery', chargeDuration: 1.5, recoveryDuration: 0.45, kiDrainPercentPerSec: 1.6, attackMultiplier: 1.6, speedMultiplier: 1.55, chargeSound: 'common_charging_up', releaseSound: 'char_energy_recovery', aura: [133, 136], transformSetId: 33, transformScale: 1.0, transformDuration: 9999 },
  30: { category: 'transform', prepareClip: 'energy_recovery', releaseClip: 'energy_recovery', chargeDuration: 1.5, recoveryDuration: 0.45, kiDrainPercentPerSec: 1.6, attackMultiplier: 1.65, speedMultiplier: 1.55, chargeSound: 'common_charging_up', releaseSound: 'char_energy_recovery', aura: [153, 156], transformSetId: 72, transformScale: 1.0, transformDuration: 9999 },
  31: { category: 'transform', prepareClip: 'energy_recovery', releaseClip: 'energy_recovery', chargeDuration: 1.5, recoveryDuration: 0.45, kiDrainPercentPerSec: 1.6, attackMultiplier: 1.6, speedMultiplier: 1.55, chargeSound: 'common_charging_up', releaseSound: 'char_energy_recovery', aura: [157, 160], transformSetId: 102, transformScale: 1.0, transformDuration: 9999 },
  32: { category: 'transform', prepareClip: 'energy_recovery', releaseClip: 'energy_recovery', chargeDuration: 1.5, recoveryDuration: 0.45, kiDrainPercentPerSec: 1.6, attackMultiplier: 1.65, speedMultiplier: 1.55, chargeSound: 'common_charging_up', releaseSound: 'char_energy_recovery', aura: [157, 160], transformSetId: 251, transformScale: 1.0, transformDuration: 9999 },
};

export function createInitialSkillsConfig(parsedSkills, skillEffects) {
  const effectMap = new Map(skillEffects.map((e) => [e.effectId, e]));
  const skills = parsedSkills.map((s) => {
    const p = DEFAULT_SKILL_PROFILES[s.id] || {};
    const lvl = s.maxLevel || {};
    const beamEff = effectMap.get(p.beamEffectId || lvl.effectAnimId);
    const projEff = effectMap.get(p.projectileEffectId || lvl.effectAnimId);
    const defOriginX = p.handOffsetX ?? 0.46;
    const defOriginY = p.handOffsetY ?? 0.02;

    return {
      id: s.id,
      name: s.name,
      iconId: s.iconId,
      category: p.category || 'projectile',
      cooldownSec: round2((lvl.cooldownMs || 0) / 1000),
      manaCost: lvl.manaCost || 0,
      damagePercent: lvl.damagePercent || 100,
      range: Math.max(2, Math.round(((lvl.attackRangeX || 800) / 100) * 10) / 10),
      pulses: p.pulses || 1,
      pulseInterval: p.pulseInterval || 0.16,
      prepareClip: p.prepareClip || '',
      releaseClip: p.releaseClip || '',
      prepareFps: p.prepareFps || 12,
      releaseFps: p.releaseFps || 12,
      releaseFrameIndex: 0,
      chargeDuration: round2(p.chargeDuration ?? 0.8),
      recoveryDuration: round2(p.recoveryDuration ?? 0.45),
      chargeSound: p.chargeSound ?? 'common_charging_up',
      releaseSound: p.releaseSound ?? '',
      impactSound: p.impactSound ?? 'common_boom',

      // Diem xuat phat Tia chuong / Dan bay (doc lap 100%, khong anh huong VFX khac)
      overrideHandOffset: false,
      handOffsetX: defOriginX,
      handOffsetY: defOriginY,
      castOriginFrameKeys: [],

      overrideCastVfx: s.id === 1,
      aura: {
        name: 'Hào quang',
        phase: 'prepare',
        enabled: !!p.aura,
        anchor: 'body',
        frames: p.aura ? range(p.aura[0], p.aura[1]) : [129, 130, 131, 132],
        offsetX: 0,
        offsetY: 0.25,
        height: 2.35,
        duration: round2((p.chargeDuration ?? 0.8) + 0.1),
        fps: 14,
        growFrom: 0.35,
        orderOffset: -2,
        colorHex: '#FFFFFF',
        alpha: 0.85,
        followOwner: true,
        loop: true,
        frameKeys: [],
      },
      chargeBall: {
        name: 'Cầu tụ khí',
        phase: 'prepare',
        enabled: !!p.ball,
        anchor: 'body',
        frames: p.ball ? range(p.ball[0], p.ball[1]) : [1206, 1207, 1208, 1209, 1210],
        offsetX: p.ballX ?? 0.35,
        offsetY: p.ballY ?? 0.05,
        height: p.ballHeight || 0.95,
        duration: round2(p.chargeDuration ?? 0.8),
        fps: 16,
        growFrom: 0.2,
        orderOffset: 15,
        colorHex: '#FFFFFF',
        alpha: 1.0,
        followOwner: true,
        loop: true,
        frameKeys: [],
      },
      muzzle: {
        name: 'Tia loé tay',
        phase: 'release',
        enabled: !!p.muzzle,
        anchor: 'body',
        frames: p.muzzle ? range(p.muzzle[0], p.muzzle[1]) : [1259, 1260, 1261, 1262],
        offsetX: p.muzzleX ?? defOriginX,
        offsetY: p.muzzleY ?? defOriginY,
        height: 0.9,
        duration: 0.3,
        fps: 18,
        growFrom: 1.0,
        orderOffset: 16,
        colorHex: '#FFFFFF',
        alpha: 1.0,
        followOwner: true,
        loop: true,
        frameKeys: [],
      },
      extraCastLayers: s.id === 1 ? [
        {
          name: 'Đòn 1a (f2-4): Đấm thẳng xuyên âm',
          phase: 'release',
          enabled: true,
          anchor: 'body',
          frames: [8718, 8719, 8720],
          offsetX: -0.50,
          offsetY: -0.15,
          height: 3.74,
          duration: 0.28,
          fps: 32,
          growFrom: 1.0,
          orderOffset: 14,
          colorHex: '#FFFFFF',
          alpha: 1.0,
          followOwner: true,
          loop: false,
          clipFilter: 'melee_1',
          minFrame: 2,
          maxFrame: 4,
          frameKeys: [],
        },
        {
          name: 'Đòn 1b (f5-7): Bổ dọc sấm sét',
          phase: 'release',
          enabled: true,
          anchor: 'body',
          frames: [8712, 8713, 8714],
          offsetX: 0.50,
          offsetY: 0.50,
          height: 3.20,
          duration: 0.28,
          fps: 32,
          growFrom: 1.0,
          orderOffset: 14,
          colorHex: '#FFFFFF',
          alpha: 1.0,
          followOwner: true,
          loop: false,
          clipFilter: 'melee_1',
          minFrame: 5,
          maxFrame: 7,
          frameKeys: [],
        },
        {
          name: 'Đòn 2a (f2-4): Quét ngang lưỡi liềm',
          phase: 'release',
          enabled: true,
          anchor: 'body',
          frames: [8709, 8710, 8711],
          offsetX: 0.00,
          offsetY: 0.00,
          height: 2.94,
          duration: 0.28,
          fps: 32,
          growFrom: 1.0,
          orderOffset: 14,
          colorHex: '#FFFFFF',
          alpha: 1.0,
          followOwner: true,
          loop: false,
          clipFilter: 'melee_2',
          minFrame: 2,
          maxFrame: 4,
          frameKeys: [],
        },
        {
          name: 'Đòn 2b (f5-7): Đấm chéo tia chớp',
          phase: 'release',
          enabled: true,
          anchor: 'body',
          frames: [8706, 8707, 8708],
          offsetX: 0.10,
          offsetY: -0.30,
          height: 3.20,
          duration: 0.28,
          fps: 32,
          growFrom: 1.0,
          orderOffset: 14,
          colorHex: '#FFFFFF',
          alpha: 1.0,
          followOwner: true,
          loop: false,
          clipFilter: 'melee_2',
          minFrame: 5,
          maxFrame: 7,
          frameKeys: [],
        },
        {
          name: 'Đòn 3a (f2-4): Móc thượng phong',
          phase: 'release',
          enabled: true,
          anchor: 'body',
          frames: [8715, 8716, 8717],
          offsetX: 0.00,
          offsetY: -0.05,
          height: 2.94,
          duration: 0.28,
          fps: 32,
          growFrom: 1.0,
          orderOffset: 14,
          colorHex: '#FFFFFF',
          alpha: 1.0,
          followOwner: true,
          loop: false,
          clipFilter: 'melee_3',
          minFrame: 2,
          maxFrame: 4,
          frameKeys: [],
        },
        {
          name: 'Đòn 3b (f5-7): Đấm kết liễu xuyên âm',
          phase: 'release',
          enabled: true,
          anchor: 'body',
          frames: [8718, 8719, 8720],
          offsetX: -0.50,
          offsetY: -0.15,
          height: 3.74,
          duration: 0.28,
          fps: 32,
          growFrom: 1.0,
          orderOffset: 14,
          colorHex: '#FFFFFF',
          alpha: 1.0,
          followOwner: true,
          loop: false,
          clipFilter: 'melee_3',
          minFrame: 5,
          maxFrame: 7,
          frameKeys: [],
        },
      ] : [],

      overrideBeam: false,
      beamEffectId: p.beamEffectId ?? (lvl.effectAnimId || -1),
      beamHeadFrames: beamEff ? beamEff.frames : [197, 198, 199, 200],
      beamFps: beamEff ? beamEff.fps : 16,
      beamWidth: p.beamWidth ?? 0.46,
      beamLifetime: p.beamLifetime ?? 0.85,
      beamColorHex: p.beamColorHex || '#0DB3FF',
      arcColorHex: p.arcColorHex || '#FFF2A6',
      headScale: p.headScale ?? 0.44,

      overrideProjectile: false,
      projectileEffectId: p.projectileEffectId ?? (lvl.effectAnimId || -1),
      projectileFrames: projEff ? projEff.frames : [],
      projectileFps: projEff ? projEff.fps : 16,
      projectileSpeed: p.projectileSpeed ?? 17,
      projectileScale: p.projectileScale ?? 0.45,
      projectileTrail: true,

      overrideImpact: false,
      impactLayers: (p.impact || [[108, 112, 2.2, '#FFFFFF'], [11958, 11977, 2.4, '#FFFFFF']]).map((imp, idx) => ({
        name: s.id === 1 ? 'Tia loé đòn đánh (MeleeHurtEffect)' : `Nổ #${idx + 1}`,
        phase: 'impact',
        enabled: true,
        anchor: (p.category === 'aoe' || p.category === 'control' || p.category === 'heal') ? 'body' : 'target',
        frames: range(imp[0], imp[1]),
        offsetX: imp[4] ?? 0,
        offsetY: imp[5] ?? 0,
        height: imp[2],
        duration: imp[7] ?? (idx === 1 ? 0.85 : 0.45),
        fps: imp[6] ?? (idx === 1 ? 22 : 14),
        growFrom: idx === 1 ? 0.6 : 1.0,
        orderOffset: s.id === 1 ? 18 : (11 + idx),
        colorHex: imp[3] || '#FFFFFF',
        alpha: 1.0,
        followOwner: false,
        loop: false,
        frameKeys: [],
      })),

      overrideTransform: false,
      transformSetId: p.transformSetId ?? -1,
      transformScale: p.transformScale ?? 1.0,
      transformDuration: p.transformDuration ?? 180,
      attackMultiplier: p.attackMultiplier ?? 1.6,
      speedMultiplier: p.speedMultiplier ?? 1.55,
      hpMultiplier: p.hpMultiplier ?? 1.0,
      kiMultiplier: p.kiMultiplier ?? 1.0,
      effectDurationSec: p.effectDurationSec ?? -1,
      durationPerLevelSec: p.durationPerLevelSec ?? -1,
      kiDrainPercentPerSec: p.kiDrainPercentPerSec ?? -1,
    };
  });

  return {
    version: 2,
    freeOfflineCast: true,
    skillBarOrder: [1, 2, 14, 17, 11, 10, 8, 12, 13, 29, 3, 4, 5, 6, 7, 9, 15, 16, 18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 28, 30, 31, 32],
    skills,
  };
}

function decoupleLayerAnchor(layer, oldHandX, oldHandY, defaultPhase, defaultName) {
  if (!layer) return layer;
  if (!layer.name) layer.name = defaultName || 'VFX';
  if (!layer.phase) layer.phase = defaultPhase || 'prepare';
  if (!Array.isArray(layer.frameKeys)) layer.frameKeys = [];
  if (layer.anchor === 'hand') {
    layer.offsetX = round2((layer.offsetX || 0) + (oldHandX ?? 0.48));
    layer.offsetY = round2((layer.offsetY || 0) + (oldHandY ?? 0.0));
    layer.anchor = 'body';
  }
  return layer;
}

export function migrateSkillsConfigToV2(existingCfg, parsedSkills, skillEffects) {
  const fresh = createInitialSkillsConfig(parsedSkills, skillEffects);
  if (!existingCfg || !Array.isArray(existingCfg.skills)) return fresh;

  const freshMap = new Map(fresh.skills.map((s) => [s.id, s]));
  const isV1 = (existingCfg.version || 1) < 2;

  const migratedSkills = fresh.skills.map((defSkill) => {
    const old = existingCfg.skills.find((x) => x.id === defSkill.id);
    if (!old) return defSkill;

    const hadUserEdits = !!(
      old.overrideHandOffset ||
      old.overrideCastVfx ||
      old.overrideBeam ||
      old.overrideProjectile ||
      old.overrideImpact ||
      old.overrideTransform
    );

    // Neu skill o ban v1 chua tung duoc chinh sua, nang cap thang len bo default v2 doc lap chuan
    if (isV1 && !hadUserEdits) {
      return defSkill;
    }

    const oldHandX = old.handOffsetX ?? defSkill.handOffsetX;
    const oldHandY = old.handOffsetY ?? defSkill.handOffsetY;
    return {
      ...defSkill,
      ...old,
      castOriginFrameKeys: Array.isArray(old.castOriginFrameKeys) ? old.castOriginFrameKeys : [],
      aura: decoupleLayerAnchor(old.aura || defSkill.aura, oldHandX, oldHandY, 'prepare', 'Hào quang'),
      chargeBall: decoupleLayerAnchor(old.chargeBall || defSkill.chargeBall, oldHandX, oldHandY, 'prepare', 'Cầu tụ khí'),
      muzzle: decoupleLayerAnchor(old.muzzle || defSkill.muzzle, oldHandX, oldHandY, 'release', 'Tia loé tay'),
      extraCastLayers: Array.isArray(old.extraCastLayers)
        ? old.extraCastLayers.map((ex, i) => decoupleLayerAnchor(ex, oldHandX, oldHandY, ex?.phase || 'prepare', ex?.name || `VFX phụ #${i + 1}`))
        : [],
      impactLayers: Array.isArray(old.impactLayers)
        ? old.impactLayers.map((imp, i) => decoupleLayerAnchor(imp, oldHandX, oldHandY, 'impact', imp?.name || `Nổ #${i + 1}`))
        : defSkill.impactLayers,
    };
  });

  return {
    version: 2,
    freeOfflineCast: existingCfg.freeOfflineCast !== false,
    skillBarOrder: Array.isArray(existingCfg.skillBarOrder) && existingCfg.skillBarOrder.length
      ? existingCfg.skillBarOrder
      : fresh.skillBarOrder,
    skills: migratedSkills,
  };
}

export function createInitialUiConfig() {
  return {
    version: 1,
    presetName: 'Chuẩn Ngọc Rồng PC (960x540)',
    windowWidth: 960,
    windowHeight: 540,
    fullscreen: false,
    cameraOrthoSize: 4.5,
    defaultMenuExpanded: false,
    closeModalOnBackdrop: true,
    modalScale: 0.96,
    skillColumns: 10,
    skillSlotSize: 68,
    skillGap: 6,
    quickItemCount: 1,
    widgets: [
      { id: 'statusPanel', label: 'Thanh máu & Nhân vật', anchor: 'top-left', visible: true, x: 8, y: 6, w: 420, h: 144, scale: 0.78, opacity: 1.0 },
      { id: 'currencyBar', label: 'Vàng, Đậu & Túi đồ', anchor: 'top-left', visible: true, x: 10, y: 122, w: 310, h: 42, scale: 0.9, opacity: 0.95 },
      { id: 'monsterHpBar', label: 'Thanh máu Mục tiêu', anchor: 'top-center', visible: true, x: 670, y: 8, w: 580, h: 60, scale: 0.85, opacity: 1.0 },
      { id: 'mapBadge', label: 'Tên Bản đồ', anchor: 'top-right', visible: true, x: 1530, y: 8, w: 240, h: 42, scale: 0.92, opacity: 1.0 },
      { id: 'zoneBadge', label: 'Khu vực', anchor: 'top-right', visible: true, x: 1776, y: 8, w: 132, h: 42, scale: 0.92, opacity: 1.0 },
      { id: 'menuToggle', label: 'Nút Mở Menu', anchor: 'top-right', visible: true, x: 1844, y: 56, w: 62, h: 62, scale: 1.0, opacity: 1.0 },
      { id: 'menuGrid', label: 'Bảng Menu Chức năng', anchor: 'top-right', visible: true, x: 1410, y: 124, w: 496, h: 190, scale: 0.92, opacity: 0.96 },
      { id: 'joystick', label: 'Joystick Cảm ứng (Mobile)', anchor: 'bottom-left', visible: false, x: 36, y: 790, w: 230, h: 230, scale: 1.0, opacity: 0.8 },
      { id: 'chatButton', label: 'Nút Trò chuyện', anchor: 'bottom-left', visible: true, x: 14, y: 1006, w: 64, h: 58, scale: 1.0, opacity: 0.92 },
      { id: 'skillBar', label: 'Thanh 10 Kỹ năng', anchor: 'bottom-center', visible: true, x: 593, y: 998, w: 734, h: 72, scale: 1.0, opacity: 1.0 },
      { id: 'quickItems', label: 'Ô Đậu thần [Q]', anchor: 'bottom-right', visible: true, x: 1824, y: 992, w: 76, h: 76, scale: 1.0, opacity: 1.0 },
      { id: 'targetButton', label: 'Đổi mục tiêu [Tab]', anchor: 'bottom-right', visible: false, x: 1658, y: 972, w: 76, h: 76, scale: 1.0, opacity: 1.0 },
      { id: 'autoButton', label: 'Tự động đánh [F]', anchor: 'bottom-right', visible: false, x: 1814, y: 828, w: 76, h: 76, scale: 1.0, opacity: 1.0 },
      { id: 'attackButton', label: 'Nút Đánh thường [J]', anchor: 'bottom-right', visible: false, x: 1756, y: 914, w: 138, h: 138, scale: 1.0, opacity: 1.0 },
      { id: 'keyHelp', label: 'Dòng nhắc phím tắt', anchor: 'bottom-center', visible: false, x: 460, y: 1054, w: 1000, h: 22, scale: 1.0, opacity: 0.65 },
    ],
    menuItems: [
      { action: 'Túi đồ', label: 'Túi đồ', mainImgId: 8, visible: true },
      { action: 'Trang bị', label: 'Trang bị', mainImgId: 4, visible: true },
      { action: 'Cửa hàng', label: 'Cửa hàng', mainImgId: 1, visible: true },
      { action: 'Nhiệm vụ', label: 'Nhiệm vụ', mainImgId: 2, visible: true },
      { action: 'Bản đồ', label: 'Bản đồ', mainImgId: 3, visible: true },
      { action: 'Phúc lợi', label: 'Phúc lợi', mainImgId: 6, visible: true },
      { action: 'Vòng quay', label: 'Vòng quay', mainImgId: 7, visible: true },
      { action: 'Hòm thư', label: 'Hòm thư', mainImgId: 9, visible: true },
      { action: 'BXH', label: 'BXH', mainImgId: 5, visible: true },
      { action: 'Cài đặt', label: 'Cài đặt', mainImgId: 10, visible: true },
    ],
  };
}
