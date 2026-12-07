package org.example.ui;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.scene.Geometry;
import com.jme3.scene.Spatial;
import com.jme3.scene.shape.Quad;

final class BattleUi {

    static final ColorRGBA INK = new ColorRGBA(0.035f, 0.075f, 0.11f, 0.91f);
    static final ColorRGBA CYAN = new ColorRGBA(0.59f, 0.92f, 0.93f, 1f);
    static final ColorRGBA WHITE = new ColorRGBA(0.94f, 0.97f, 0.95f, 1f);
    static final ColorRGBA AMBER = new ColorRGBA(1f, 0.71f, 0.31f, 1f);
    static final ColorRGBA RED = new ColorRGBA(1f, 0.41f, 0.35f, 1f);
    static final ColorRGBA GREEN = new ColorRGBA(0.42f, 0.95f, 0.66f, 1f);

    private final AssetManager assets;
    private final BitmapFont font;

    BattleUi(AssetManager assets) {
        this.assets = assets;
        font = assets.loadFont("Interface/Fonts/Default.fnt");
    }

    Material material(ColorRGBA color) {
        Material material = new Material(assets, "Common/MatDefs/Misc/Unshaded.j3md");
        material.setColor("Color", color);
        material.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        return material;
    }

    Geometry quad(String name, float width, float height, float x, float y, float z, ColorRGBA color) {
        Geometry geometry = new Geometry(name, new Quad(width, height));
        geometry.setMaterial(material(color));
        geometry.setLocalTranslation(x, y, z);
        return geometry;
    }

    BitmapText label(float size, ColorRGBA color) {
        BitmapText text = new BitmapText(font);
        text.setSize(size);
        text.setColor(color);
        return text;
    }

    static void visible(Spatial spatial, boolean visible) {
        spatial.setCullHint(visible ? Spatial.CullHint.Inherit : Spatial.CullHint.Always);
    }
}
