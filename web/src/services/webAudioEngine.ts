import type { AudioEffectsConfig } from '../types/models';

export const DEFAULT_AUDIO_EFFECTS: AudioEffectsConfig = {
  enabled: false,
  voiceBoost: false,
  skipSilence: false,
  bassGainDb: 0,
  midGainDb: 0,
  trebleGainDb: 0,
};

/**
 * Lightweight Web Audio API processor providing voice boost, 3-band EQ,
 * and RMS energy readout for linear visualizers and silence detection.
 * Safely degrades if a cross-origin audio stream blocks Web Audio capture.
 */
export class WebAudioDsp {
  private ctx: AudioContext | null = null;
  private source: MediaElementAudioSourceNode | null = null;
  private bassFilter: BiquadFilterNode | null = null;
  private midFilter: BiquadFilterNode | null = null;
  private trebleFilter: BiquadFilterNode | null = null;
  private gainNode: GainNode | null = null;
  private analyser: AnalyserNode | null = null;
  private timeData: Uint8Array<ArrayBuffer> | null = null;
  private attachedEl: HTMLAudioElement | null = null;
  private unavailable = false;

  attach(audioEl: HTMLAudioElement): boolean {
    if (this.unavailable) return false;
    if (this.attachedEl === audioEl && this.ctx) return true;
    try {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      if (!AudioCtx) {
        this.unavailable = true;
        return false;
      }
      const ctx = new AudioCtx();
      const source = ctx.createMediaElementSource(audioEl);
      const bass = ctx.createBiquadFilter();
      bass.type = 'lowshelf';
      bass.frequency.value = 180;

      const mid = ctx.createBiquadFilter();
      mid.type = 'peaking';
      mid.frequency.value = 1800;
      mid.Q.value = 1.1;

      const treble = ctx.createBiquadFilter();
      treble.type = 'highshelf';
      treble.frequency.value = 4200;

      const gain = ctx.createGain();
      const analyser = ctx.createAnalyser();
      analyser.fftSize = 256;

      source.connect(bass);
      bass.connect(mid);
      mid.connect(treble);
      treble.connect(gain);
      gain.connect(analyser);
      analyser.connect(ctx.destination);

      this.ctx = ctx;
      this.source = source;
      this.bassFilter = bass;
      this.midFilter = mid;
      this.trebleFilter = treble;
      this.gainNode = gain;
      this.analyser = analyser;
      this.timeData = new Uint8Array(new ArrayBuffer(analyser.fftSize));
      this.attachedEl = audioEl;
      return true;
    } catch {
      this.unavailable = true;
      return false;
    }
  }

  resumeIfSuspended(): void {
    if (this.ctx && this.ctx.state === 'suspended') {
      this.ctx.resume().catch(() => undefined);
    }
  }

  applyEffects(effects: AudioEffectsConfig): void {
    if (!this.bassFilter || !this.midFilter || !this.trebleFilter || !this.gainNode || !this.ctx) {
      return;
    }
    const now = this.ctx.currentTime;
    if (!effects.enabled) {
      this.bassFilter.gain.setTargetAtTime(0, now, 0.04);
      this.midFilter.gain.setTargetAtTime(0, now, 0.04);
      this.trebleFilter.gain.setTargetAtTime(0, now, 0.04);
      this.gainNode.gain.setTargetAtTime(1, now, 0.04);
      return;
    }
    const voiceBoostMid = effects.voiceBoost ? 5.5 : 0;
    const voiceBoostHigh = effects.voiceBoost ? 2.5 : 0;
    const voiceBoostGain = effects.voiceBoost ? 1.25 : 1.0;

    this.bassFilter.gain.setTargetAtTime(effects.bassGainDb, now, 0.04);
    this.midFilter.gain.setTargetAtTime(effects.midGainDb + voiceBoostMid, now, 0.04);
    this.trebleFilter.gain.setTargetAtTime(effects.trebleGainDb + voiceBoostHigh, now, 0.04);
    this.gainNode.gain.setTargetAtTime(voiceBoostGain, now, 0.04);
  }

  /** Returns normalized RMS energy in [0, 1]. Returns -1 if analyser is unavailable. */
  getRmsLevel(): number {
    if (!this.analyser || !this.timeData) return -1;
    try {
      this.analyser.getByteTimeDomainData(this.timeData);
      let sum = 0;
      for (let i = 0; i < this.timeData.length; i += 1) {
        const v = (this.timeData[i] - 128) / 128;
        sum += v * v;
      }
      return Math.min(1, Math.sqrt(sum / this.timeData.length) * 3.2);
    } catch {
      return -1;
    }
  }

  dispose(): void {
    try {
      this.source?.disconnect();
      this.ctx?.close().catch(() => undefined);
    } catch {
      // Ignore cleanup errors.
    }
    this.ctx = null;
    this.source = null;
    this.attachedEl = null;
  }
}
