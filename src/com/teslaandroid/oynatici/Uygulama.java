package com.teslaandroid.oynatici;

import android.app.Application;

/** Loads the colour theme before any screen or the music service is made. */
public final class Uygulama extends Application {
  @Override public void onCreate() {
    super.onCreate();
    Tema.load(this);
    Dil.load(this);
  }
}
