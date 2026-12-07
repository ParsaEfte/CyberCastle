package org.example.map;

import com.jme3.asset.AssetManager;
import com.jme3.light.AmbientLight;
import com.jme3.light.DirectionalLight;
import com.jme3.material.Material;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.post.FilterPostProcessor;
import com.jme3.post.filters.FogFilter;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Node;

final class EnvironmentManager {

    private final AssetManager assets;
    private final ViewPort view;
    private FilterPostProcessor atmosphere;
    private Node litRoot;
    private DirectionalLight sun;
    private AmbientLight ambient;

    EnvironmentManager(AssetManager assets, ViewPort view) {
        this.assets = assets;
        this.view = view;
    }

    void activate(Node scene, MapDefinition.Environment settings) {
        clear();
        litRoot = scene;
        sun = new DirectionalLight();
        sun.setDirection(new Vector3f(-0.5f, -0.8f, -0.4f).normalizeLocal());
        sun.setColor(color(settings.sunlight()));
        scene.addLight(sun);

        ambient = new AmbientLight();
        ambient.setColor(color(settings.ambient()));
        scene.addLight(ambient);

        ColorRGBA sky = color(settings.sky());
        view.setBackgroundColor(sky);
        if (settings.fogDistance() > 0) {
            atmosphere = new FilterPostProcessor(assets);
            // Keep the fog buffer single-sampled for desktop GL drivers without multisample textures.
            atmosphere.addFilter(new FogFilter(sky, settings.fogDensity(), settings.fogDistance()));
            view.addProcessor(atmosphere);
        }
    }

    void clear() {
        if (litRoot != null) {
            litRoot.removeLight(sun);
            litRoot.removeLight(ambient);
            litRoot = null;
        }
        if (atmosphere != null) {
            view.removeProcessor(atmosphere);
            atmosphere = null;
        }
    }

    static Material solid(AssetManager assets, MapDefinition.Rgb rgb) {
        Material material = new Material(assets, "Common/MatDefs/Light/Lighting.j3md");
        material.setBoolean("UseMaterialColors", true);
        material.setColor("Diffuse", color(rgb));
        material.setColor("Ambient", color(rgb));
        material.setColor("Specular", ColorRGBA.Black);
        return material;
    }

    private static ColorRGBA color(MapDefinition.Rgb value) {
        return new ColorRGBA(value.red(), value.green(), value.blue(), 1);
    }
}
