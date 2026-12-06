package mz.blackline.launcher;

/** Car apps the launcher always shows. If one is not installed, tapping it opens its Play Store page. */
final class Catalog {
    final String pkg, label; final int icon, color; final boolean brand;

    Catalog(String pkg, String label, int icon, int color, boolean brand) {
        this.pkg = pkg; this.label = label; this.icon = icon; this.color = color; this.brand = brand;
    }

    static final String MAPS = "com.google.android.apps.maps";
    static final String SPOTIFY = "com.spotify.music";
    static final String WAZE = "com.waze";
    static final String STORE = "com.android.vending";

    static final Catalog[] ALL = {
            new Catalog(MAPS, "Maps", R.drawable.br_googlemaps, 0xFF34A853, true),
            new Catalog(SPOTIFY, "Spotify", R.drawable.br_spotify, 0xFF1DB954, true),
            new Catalog("com.google.android.youtube", "YouTube", R.drawable.br_youtube, 0xFFFF0033, true),
            new Catalog("com.whatsapp", "WhatsApp", R.drawable.br_whatsapp, 0xFF25D366, true),
            new Catalog(WAZE, "Waze", R.drawable.br_waze, 0xFF33CCFF, true),
            new Catalog("com.google.android.apps.youtube.music", "YouTube Music", R.drawable.br_youtubemusic, 0xFFFF0033, true),
            new Catalog("au.com.shiftyjelly.pocketcasts", "Podcasts", R.drawable.ic_podcast, 0xFFF43E37, false),
            new Catalog("com.jonathanpuckey.radiogarden", "Rádio", R.drawable.ic_radio, 0xFF2E7D32, false),
    };

    static Catalog find(String pkg) {
        for (Catalog c : ALL) if (c.pkg.equals(pkg)) return c;
        return null;
    }
}
