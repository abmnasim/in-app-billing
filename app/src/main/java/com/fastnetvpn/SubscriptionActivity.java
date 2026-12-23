package com.fastnetvpn;

import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.android.billingclient.api.ProductDetails;

import java.util.List;

public class SubscriptionActivity extends AppCompatActivity {

    private BillingManager billingManager;
    private LinearLayout plansContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.enableEdgeToEdge(getWindow());
        setContentView(R.layout.activity_subscription2);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        plansContainer = findViewById(R.id.plansContainer);

        billingManager = BillingManager.getInstance(getApplicationContext());

        billingManager.setProductDetailsListener(
                new BillingManager.ProductDetailsListener() {
                    @Override
                    public void onProductDetailsLoaded(List<ProductDetails.SubscriptionOfferDetails> offers) {
                        runOnUiThread(() -> displayPlans(offers));
                    }

                    @Override
                    public void onProductDetailsFailed(String message) {
                        runOnUiThread(() -> Toast.makeText(SubscriptionActivity.this, "Unable to load plans", Toast.LENGTH_SHORT).show());
                    }
                }
        );

        // Ensure billing is initialized
        if (!billingManager.isReady()) {
            billingManager.initialize();
        }
    }

    private void displayPlans(List<ProductDetails.SubscriptionOfferDetails> offers) {
        plansContainer.removeAllViews();

        if (offers.isEmpty()) {
            Toast.makeText(this, "No subscription plans available", Toast.LENGTH_SHORT).show();
            return;
        }

        for (ProductDetails.SubscriptionOfferDetails offer : offers) {
            String basePlanId = offer.getBasePlanId();
            String offerToken = offer.getOfferToken();

            List<ProductDetails.PricingPhase> phases = offer.getPricingPhases().getPricingPhaseList();

            if (phases.isEmpty()) continue;

            // Find recurring pricing phase.
            ProductDetails.PricingPhase recurringPhase = phases.get(phases.size() - 1);

            String price = recurringPhase.getFormattedPrice();
            String billingPeriod = recurringPhase.getBillingPeriod();

            addPlanCard(basePlanId, price, billingPeriod, offerToken);
        }
    }

    private void addPlanCard(String basePlanId, String price, String billingPeriod, String offerToken) {
        LinearLayout card = new LinearLayout(this);

        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(40, 35, 40, 35);
        card.setBackgroundResource(R.drawable.subscription_card_background);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

        cardParams.setMargins(20, 15, 20, 15);
        card.setLayoutParams(cardParams);

        TextView title = new TextView(this);
        title.setText(formatBasePlanName(basePlanId));
        title.setTextSize(20);
        title.setGravity(Gravity.CENTER);

        TextView priceView = new TextView(this);
        priceView.setText(price);
        priceView.setTextSize(26);
        priceView.setGravity(Gravity.CENTER);

        TextView periodView = new TextView(this);
        periodView.setText("Billing period: " + billingPeriod);
        periodView.setTextSize(14);
        periodView.setGravity(Gravity.CENTER);

        Button subscribeButton = new Button(this);
        subscribeButton.setText("Subscribe");

        subscribeButton.setOnClickListener(v -> {
            billingManager.launchSubscription(
                    this,
                    offerToken
            );
        });

        card.addView(title);
        card.addView(priceView);
        card.addView(periodView);
        card.addView(subscribeButton);

        plansContainer.addView(card);
    }

    private String formatBasePlanName(String basePlanId) {
        switch (basePlanId) {
            case "monthly":
                return "1 Month Plan";
            case "quarterly":
                return "3 Months Plan";
            case "six_months":
                return "6 Months Plan";
            case "yearly":
                return "12 Months Plan";
            default:
                return basePlanId;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (billingManager != null && billingManager.isReady()) {
            billingManager.inAppMessaging(this);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        billingManager.setProductDetailsListener(null);
    }
}