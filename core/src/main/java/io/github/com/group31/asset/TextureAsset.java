package io.github.com.group31.asset;

import com.badlogic.gdx.assets.AssetDescriptor;
import com.badlogic.gdx.assets.loaders.TextureLoader;
import com.badlogic.gdx.graphics.Texture;

public enum TextureAsset implements Asset<Texture> {
    MENU_BACKGROUND("ui/snow-village.png", Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest),
    SILVER_COIN("maps/objects/SilverCoin.png", Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest),
    HEIRLOOM_ROD("graphics/quests/heirloom-rod.png", Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest),
    SPRING_WATER("graphics/quests/spring-water.png", Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest),
    FROZEN_HEART("graphics/quests/frozen-heart.png", Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);

    private final AssetDescriptor<Texture> descriptor;

    TextureAsset(String path, Texture.TextureFilter minFilter, Texture.TextureFilter magFilter) {
        TextureLoader.TextureParameter params = new TextureLoader.TextureParameter();
        params.minFilter = minFilter;
        params.magFilter = magFilter;
        params.genMipMaps = false;
        this.descriptor = new AssetDescriptor<>(path, Texture.class, params);
    }

    @Override
    public AssetDescriptor<Texture> getDescriptor() {
        return descriptor;
    }
}
