package com.example.species;

import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.bumptech.glide.Registry;
import com.bumptech.glide.annotation.GlideModule;
import com.bumptech.glide.module.AppGlideModule;
import com.bumptech.glide.integration.okhttp3.OkHttpUrlLoader;

import java.io.InputStream;

import okhttp3.OkHttpClient;

/**
 * Forces Glide to use OkHttp for networking (helps with some Cloudinary URLs / devices).
 */
@GlideModule
public final class SpeciesGlideModule extends AppGlideModule {
    @Override
    public void registerComponents(
            @NonNull android.content.Context context,
            @NonNull Glide glide,
            @NonNull Registry registry
    ) {
        OkHttpClient client = new OkHttpClient.Builder().build();
        registry.replace(
                com.bumptech.glide.load.model.GlideUrl.class,
                InputStream.class,
                new OkHttpUrlLoader.Factory(client)
        );
    }
}

