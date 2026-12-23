package com.fastnetvpn;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class SplashActivity extends AppCompatActivity {

    private static final String TAG = "SplashActivity";
    private boolean navigated = false;
    private ProgressBar progressBar;
    private TextView loadingText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_splash);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        progressBar = findViewById(R.id.progressBar);
        loadingText = findViewById(R.id.loadingText);

        showLoading("Initializing...");

        BillingManager billingManager = BillingManager.getInstance(getApplicationContext());

        billingManager.setBillingConnectionListener(
                new BillingManager.BillingConnectionListener() {
                    @Override
                    public void onBillingReady() {
                        runOnUiThread(() -> {
                            showLoading("Loading...");
                            openMainActivity();
                        });
                    }

                    @Override
                    public void onBillingFailed(String message) {
                        runOnUiThread(() -> {
                            Log.e(TAG, "Billing failed: " + message);

                            showLoading("Starting app...");

                            // Continue without billing if appropriate.
                            openMainActivity();
                        });
                    }
                }
        );

        billingManager.initialize();
    }

    private void showLoading(String message) {
        progressBar.setVisibility(android.view.View.VISIBLE);
        loadingText.setVisibility(android.view.View.VISIBLE);
        loadingText.setText(message);
    }

    private void openMainActivity() {
        if (navigated || isFinishing() || isDestroyed()) {
            return;
        }
        navigated = true;
        startActivity(new Intent(SplashActivity.this, MainActivity.class));
        finish();
    }
}