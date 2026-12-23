package com.fastnetvpn;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {

    private static final String TAG = "MainActivity";

    private TextView tvSubscriptionStatus;
    private Button btnSubscription;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        tvSubscriptionStatus = findViewById(R.id.tvSubscriptionStatus);
        btnSubscription = findViewById(R.id.btnSubscription);

        BillingManager billingManager = BillingManager.getInstance(getApplicationContext());

        // Initial status
        updateSubscriptionStatus(billingManager.isPremium());

        billingManager.setSubscriptionStatusListener(isPremium -> {
            runOnUiThread(() -> updateSubscriptionStatus(isPremium));
        });

        // Open subscription screen
        btnSubscription.setOnClickListener(v -> {
            Intent intent = new Intent(MainActivity.this, SubscriptionActivity.class);
            startActivity(intent);
        });
    }

    private void updateSubscriptionStatus(boolean isPremium) {

        if (isPremium) {
            tvSubscriptionStatus.setText("Premium: Active");
            btnSubscription.setText("Manage Subscription");

            Log.d(TAG, "Premium subscription is active");

        } else {
            tvSubscriptionStatus.setText("Premium: Inactive");
            btnSubscription.setText("Get Premium");

            Log.d(TAG, "Premium subscription is inactive");
        }
    }
}