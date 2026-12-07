package org.example.audio;

import com.jme3.asset.AssetManager;
import com.jme3.audio.AudioBuffer;
import com.jme3.audio.AudioData;
import com.jme3.audio.AudioKey;
import com.jme3.audio.AudioNode;
import com.jme3.scene.Node;
import com.jme3.util.BufferUtils;

import java.nio.ByteOrder;
import java.util.EnumMap;

public class SoundManager {
    public enum Cue { ALERT, SHIELD, PHASE, WAVE, VICTORY }

    private final AudioNode shootAudio;
    private final AudioNode explosionAudio;
    private final EnumMap<Cue, AudioNode> cues = new EnumMap<>(Cue.class);
    private boolean muted = false;

    public SoundManager(AssetManager assetManager, Node rootNode, boolean audioAvailable) {
        shootAudio = audioAvailable ? load(assetManager, rootNode, "sounds/shoot.wav", 0.85f) : null;
        explosionAudio = audioAvailable ? load(assetManager, rootNode, "sounds/explosion.wav", 1f) : null;
        if (audioAvailable) {
            addCue(rootNode, Cue.ALERT, 390, 590, 0.17);
            addCue(rootNode, Cue.SHIELD, 730, 470, 0.20);
            addCue(rootNode, Cue.PHASE, 230, 380, 0.42);
            addCue(rootNode, Cue.WAVE, 510, 690, 0.26);
            addCue(rootNode, Cue.VICTORY, 440, 880, 0.50);
        }
    }

    private void addCue(Node root, Cue cue, float start, float end, double duration) {
        int rate = 22050;
        int samples = (int) (rate * duration);
        var pcm = BufferUtils.createByteBuffer(samples * Short.BYTES).order(ByteOrder.nativeOrder());
        double phase = 0;
        for (int i = 0; i < samples; i++) {
            double progress = (double) i / samples;
            phase += 2 * Math.PI * (start + (end - start) * progress) / rate;
            double envelope = Math.min(1, progress * 18) * (1 - progress);
            pcm.putShort((short) (Math.sin(phase) * envelope * 8500));
        }
        pcm.flip();
        AudioBuffer buffer = new AudioBuffer();
        buffer.setupFormat(1, 16, rate);
        buffer.updateData(pcm);
        AudioNode tone = new AudioNode(buffer, new AudioKey("Encounter/" + cue + ".wav"));
        tone.setPositional(false);
        tone.setVolume(0.55f);
        root.attachChild(tone);
        cues.put(cue, tone);
    }

    private AudioNode load(AssetManager assets, Node root, String path, float volume) {
        try {
            AudioNode audio = new AudioNode(assets, path, AudioData.DataType.Buffer);
            audio.setPositional(false);
            audio.setLooping(false);
            audio.setVolume(volume);
            root.attachChild(audio);
            return audio;
        } catch (RuntimeException error) {
            System.err.println("Unable to load " + path + ": " + error.getMessage());
            return null;
        }
    }

    public void playShoot() {
        if (!muted && shootAudio != null) {
            shootAudio.playInstance();
        }
    }

    public void playExplosion() {
        if (!muted && explosionAudio != null) {
            explosionAudio.playInstance();
        }
    }

    public void playCue(Cue cue) {
        AudioNode audio = cues.get(cue);
        if (!muted && audio != null) audio.playInstance();
    }

    public void toggleMute() {
        muted = !muted;
    }

    public boolean isMuted() {
        return muted;
    }



}
