package com.gathin.tvhome;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The rows apps publish to the TV provider: Continue watching (Watch Next) and their preview channels, grouped by
 * app for the top shelf. Needs READ_TV_LISTINGS (pm grant); without it, or where an app publishes nothing, an
 * app simply has no row. See docs/watch-next.md for what each app publishes and the provider's quirks.
 */
final class ContinueShelf {
    private ContinueShelf() {}

    static final int MAX_ITEMS = 10;
    private static final long MAX_AGE_MS = 120L * 24 * 3600 * 1000;

    static final class Item {
        final String title;
        final String subtitle;
        final String poster;
        final String intentUri;
        /** 0 to 1, or -1 when the app gave no position. */
        final float progress;
        final int rank;
        final long engaged;

        Item(String title, String subtitle, String poster, String intentUri, float progress, int rank, long engaged) {
            this.title = title;
            this.subtitle = subtitle;
            this.poster = poster;
            this.intentUri = intentUri;
            this.progress = progress;
            this.rank = rank;
            this.engaged = engaged;
        }
    }

    private static final String[] WATCH_NEXT = {"package_name", "title", "episode_title", "season_display_number",
            "episode_display_number", "poster_art_uri", "thumbnail_uri", "intent_uri", "watch_next_type",
            "last_engagement_time_utc_millis", "last_playback_position_millis", "duration_millis"};
    private static final String[] PREVIEW = {"package_name", "title", "episode_title", "season_display_number",
            "episode_display_number", "poster_art_uri", "thumbnail_uri", "intent_uri",
            "last_playback_position_millis", "duration_millis", "browsable", "channel_id"};
    private static final String[] CHANNEL = {"_id", "display_name"};

    /**
     * Off the main thread: three provider queries. An app named in onlyChannel keeps just that preview channel's
     * rows (matched by display name, case ignored) and none of its Watch Next rows.
     */
    static Map<String, List<Item>> load(Context context, Map<String, String> onlyChannel) {
        Map<String, List<Item>> byApp = new HashMap<>();
        ContentResolver resolver = context.getContentResolver();
        long now = System.currentTimeMillis();
        Map<Long, String> channelNames = new HashMap<>();
        read(resolver, Uri.parse("content://android.media.tv/channel"), CHANNEL,
                c -> channelNames.put(c.getLong(0), c.getString(1)));
        read(resolver, Uri.parse("content://android.media.tv/watch_next_program"), WATCH_NEXT, c -> {
            if (onlyChannel.containsKey(c.getString(0))) return;
            long engaged = c.getLong(9);
            float progress = progress(c.getLong(10), c.getLong(11));
            if (engaged > 0 && now - engaged > MAX_AGE_MS) return;
            if (progress >= 0.95f) return;
            int type = c.isNull(8) ? 0 : c.getInt(8);
            add(byApp, c, typeLabel(type), progress, type, engaged);
        });
        read(resolver, Uri.parse("content://android.media.tv/preview_program"), PREVIEW, c -> {
            if (!c.isNull(10) && c.getInt(10) == 0) return;
            String wanted = onlyChannel.get(c.getString(0));
            if (wanted != null && !wanted.equalsIgnoreCase(channelNames.get(c.getLong(11)))) return;
            add(byApp, c, null, progress(c.getLong(8), c.getLong(9)), 10, 0);
        });
        for (List<Item> items : byApp.values()) {
            items.sort(Comparator.<Item>comparingInt(i -> i.rank).thenComparing(i -> -i.engaged));
            if (items.size() > MAX_ITEMS) items.subList(MAX_ITEMS, items.size()).clear();
        }
        return byApp;
    }

    private interface Row {
        void accept(Cursor c);
    }

    private static void read(ContentResolver resolver, Uri uri, String[] projection, Row row) {
        // No selection: without ACCESS_ALL_EPG_DATA the provider refuses one.
        try (Cursor c = resolver.query(uri, projection, null, null, null)) {
            if (c == null) return;
            while (c.moveToNext()) row.accept(c);
        } catch (RuntimeException e) {
            // No READ_TV_LISTINGS, or a provider without this table: no shelf rows.
        }
    }

    private static void add(Map<String, List<Item>> byApp, Cursor c, String kind, float progress, int rank, long engaged) {
        String pkg = c.getString(0);
        String title = c.getString(1);
        String intent = c.getString(7);
        if (TextUtils.isEmpty(pkg) || TextUtils.isEmpty(title) || TextUtils.isEmpty(intent)) return;
        String poster = !TextUtils.isEmpty(c.getString(6)) ? c.getString(6) : c.getString(5);
        List<String> parts = new ArrayList<>();
        String season = c.getString(3);
        String episode = c.getString(4);
        if (!TextUtils.isEmpty(season) && !TextUtils.isEmpty(episode)) parts.add("S" + season + " · E" + episode);
        else if (!TextUtils.isEmpty(episode)) parts.add("E" + episode);
        String episodeTitle = c.getString(2);
        if (!TextUtils.isEmpty(episodeTitle)) parts.add(episodeTitle);
        if (kind != null) parts.add(kind);
        byApp.computeIfAbsent(pkg, k -> new ArrayList<>())
                .add(new Item(title, TextUtils.join("  ·  ", parts), poster, intent, progress, rank, engaged));
    }

    private static float progress(long position, long duration) {
        return position > 0 && duration > 0 ? Math.min(1f, position / (float) duration) : -1f;
    }

    private static String typeLabel(int type) {
        switch (type) {
            case 1: return "Next episode";
            case 2: return "New";
            case 3: return "Watchlist";
            default: return "Continue";
        }
    }
}
