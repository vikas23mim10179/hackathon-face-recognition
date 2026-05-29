package com.datalake.sync;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import com.datalake.db.EmbeddingDatabase;
import okhttp3.*;
import org.json.JSONObject;
import java.util.concurrent.TimeUnit;

/**
 * AWS Sync Manager
 *
 * Handles:
 * 1. Detecting network availability
 * 2. Uploading offline attendance records to AWS API Gateway
 * 3. Purging local records after confirmed sync
 *
 * Call syncIfConnected() on app resume or network change broadcast
 */
public class AWSyncManager {

    // TODO: Replace with your actual AWS API Gateway endpoint
    private static final String AWS_ENDPOINT =
        "https://your-api.execute-api.ap-south-1.amazonaws.com/prod/sync";

    private final EmbeddingDatabase db;
    private final Context context;
    private final OkHttpClient client;

    public AWSyncManager(Context context) {
        this.context = context;
        this.db = new EmbeddingDatabase(context);
        this.client = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build();
    }

    /**
     * Sync unsynced attendance to AWS if network is available
     * Runs on background thread — safe to call from UI thread
     */
    public void syncIfConnected() {
        if (!isNetworkAvailable()) return;

        new Thread(() -> {
            try {
                JSONObject payload = db.getUnSyncedAttendanceJson();

                // Skip if nothing to sync
                if (payload.getJSONArray("attendance").length() == 0) return;

                RequestBody body = RequestBody.create(
                    payload.toString(),
                    MediaType.parse("application/json; charset=utf-8")
                );

                Request request = new Request.Builder()
                    .url(AWS_ENDPOINT)
                    .post(body)
                    .addHeader("Content-Type", "application/json")
                    .build();

                try (Response response = client.newCall(request).execute()) {
                    if (response.isSuccessful()) {
                        db.markAttendanceSynced();
                        db.purgeAfterSync(); // ← Safe to purge only after confirmed upload
                    }
                    // If not successful: records stay in DB, will retry next time
                }

            } catch (Exception e) {
                // Silent fail — offline-first design, will retry on next network availability
                e.printStackTrace();
            }
        }).start();
    }

    /**
     * Check if active internet connection exists
     */
    public boolean isNetworkAvailable() {
        ConnectivityManager cm = (ConnectivityManager)
            context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        NetworkInfo info = cm.getActiveNetworkInfo();
        return info != null && info.isConnected();
    }
}
