package com.fastnetvpn;

import android.app.Activity;
import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClient.ProductType;
import com.android.billingclient.api.BillingClient.BillingResponseCode;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingFlowParams.ProductDetailsParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.GetBillingConfigParams;
import com.android.billingclient.api.InAppMessageParams;
import com.android.billingclient.api.InAppMessageResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryProductDetailsParams.Product;
import com.android.billingclient.api.QueryPurchasesParams;
import com.android.billingclient.api.UnfetchedProduct;
import com.google.common.collect.ImmutableList;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class BillingManager implements PurchasesUpdatedListener {

    private static final String TAG = "BillingManager";
    private static volatile BillingManager instance;
    private final BillingClient billingClient;
    private ProductDetails productDetails;
    private boolean isConnecting = false;

    public boolean isPremium() {
        return isPremium;
    }

    // -----------------------------------------
    // LISTENERS
    // -----------------------------------------
    public interface BillingConnectionListener {
        void onBillingReady();

        void onBillingFailed(String message);
    }

    public interface ProductDetailsListener {
        void onProductDetailsLoaded(
                List<ProductDetails.SubscriptionOfferDetails> offers
        );

        void onProductDetailsFailed(String message);
    }

    public interface SubscriptionStatusListener {
        void onSubscriptionStatusChanged(boolean isPremium);
    }

    private SubscriptionStatusListener subscriptionStatusListener;
    private boolean isPremium = false;
    public void setSubscriptionStatusListener(
            SubscriptionStatusListener listener
    ) {
        this.subscriptionStatusListener = listener;

        // Immediately provide the cached status.
        if (listener != null) {
            listener.onSubscriptionStatusChanged(isPremium);
        }
    }

    private void notifySubscriptionStatusChanged() {
        if (subscriptionStatusListener != null) {
            subscriptionStatusListener.onSubscriptionStatusChanged(isPremium);
        }
    }

    public void queryPurchasesAsync() {

        if (!billingClient.isReady()) {
            Log.w(TAG, "BillingClient is not ready. Cannot query purchases.");
            return;
        }

        QueryPurchasesParams params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.SUBS)
                .build();

        billingClient.queryPurchasesAsync(params, (billingResult, purchases) -> {

            if (billingResult.getResponseCode()
                    != BillingClient.BillingResponseCode.OK) {

                Log.e(TAG, "Query purchases failed: "
                        + billingResult.getDebugMessage());

                return;
            }

            boolean activeSubscriptionFound = false;

            for (Purchase purchase : purchases) {

                if (purchase.getPurchaseState()
                        != Purchase.PurchaseState.PURCHASED) {
                    continue;
                }

                // Check whether this purchase belongs to your subscription product.
                if (purchase.getProducts().contains("PRODUCT_ID")) {

                    activeSubscriptionFound = true;

                    Log.d(TAG, "Active subscription found");
                    Log.d(TAG, "Purchase token: " + purchase.getPurchaseToken());

                    break;
                }
            }

            isPremium = activeSubscriptionFound;

            Log.d(TAG, "Premium status: " + isPremium);

            notifySubscriptionStatusChanged();
        });
    }

    private BillingConnectionListener connectionListener;
    private ProductDetailsListener productDetailsListener;


    // -----------------------------------------
    // SINGLETON
    // -----------------------------------------
    public BillingManager(Context context) {

        // [START android_playbiling_initialize_java]
        // 1. Initialize the BillingClient.

        this.billingClient = BillingClient.newBuilder(context)
                .setListener(this)
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                // [END android_playbilling_initialize_java]
                .enableAutoServiceReconnection() // Add this line to enable reconnection
                // Configure other settings.
                .build();
        // [END android_playbilling_initialize_java]
    }

    // Singleton instance
    public static BillingManager getInstance(Context context) {
        if (instance == null) {
            synchronized (BillingManager.class) {
                if (instance == null) {
                    instance = new BillingManager(context);
                }
            }
        }
        return instance;
    }

    // -----------------------------------------
    // CONNECTION LISTENER
    // -----------------------------------------
    public void setBillingConnectionListener(
            BillingConnectionListener listener
    ) {

        connectionListener = listener;

        if (listener != null && billingClient.isReady()) {
            listener.onBillingReady();
        }
    }

    // -----------------------------------------
    // PRODUCT LISTENER
    // -----------------------------------------
    public void setProductDetailsListener(ProductDetailsListener listener) {
        this.productDetailsListener = listener;

        // If already loaded, immediately return cached details.
        if (productDetails != null) {
            notifyProductDetailsLoaded();
        }
    }

    // -----------------------------------------
    // INITIALIZE BILLING
    // -----------------------------------------
    public void initialize() {
        if (billingClient.isReady()) {
            if (connectionListener != null) {
                connectionListener.onBillingReady();
            }

            return;
        }

        if (isConnecting) {
            return;
        }

        isConnecting = true;

        billingClient.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(@NonNull BillingResult billingResult) {
                isConnecting = false;

                if (billingResult.getResponseCode() == BillingResponseCode.OK) {
                    Log.d(TAG, "Billing connected successfully");

                    // Load subscription products
                    queryProductDetails();

                    // Restore existing subscriptions.
                    queryPurchasesAsync();

                    if (connectionListener != null) {
                        connectionListener.onBillingReady();
                    }
                } else {
                    Log.e(TAG, "Billing connection failed: " + billingResult.getDebugMessage());

                    if (connectionListener != null) {
                        connectionListener.onBillingFailed(billingResult.getDebugMessage());
                    }
                }
            }

            @Override
            public void onBillingServiceDisconnected() {
                isConnecting = false;

                Log.w(TAG, "Billing service disconnected");
            }
        });
    }

    // -----------------------------------------
    // QUERY PRODUCT DETAILS
    // -----------------------------------------
    private void queryProductDetails() {

        if (!billingClient.isReady()) {
            return;
        }

        // [START android_playbilling_queryproductdetails_java]
        QueryProductDetailsParams queryProductDetailsParams = QueryProductDetailsParams.newBuilder()
                .setProductList(
                        ImmutableList.of(
                                Product.newBuilder().setProductId("PRODUCT_ID")
                                        .setProductId(ProductType.SUBS)
                                        .build()
                        )
                )
                .build();

        billingClient.queryProductDetailsAsync(
                queryProductDetailsParams,
                (billingResult, fetchedProductDetailsList) -> {
                    if (billingResult.getResponseCode() == BillingResponseCode.OK) {
                        List<ProductDetails> productDetailsList = fetchedProductDetailsList.getProductDetailsList();

                        // Now that the list is populated, you can use if.
                        // For example, find a specific product.
                        if (!productDetailsList.isEmpty()) {
                            this.productDetails = productDetailsList.get(0);
                            // Any methods that require productDetails should be called from here.
                            Log.d(TAG, "Product details loaded: " + productDetails.getProductId());
                        } else {
                            Log.e(TAG, "No product details found");
                        }

                        for (UnfetchedProduct unfetchedProduct : fetchedProductDetailsList.getUnfetchedProductList()) {
                            // Handle any unfetched products as appropriate.
                            Log.e(TAG, "Unfetched product: " + unfetchedProduct.getProductId());
                        }
                    } else {
                        Log.e(TAG, "Product query failed: " + billingResult.getDebugMessage());
                        notifyProductDetailsFailed(billingResult.getDebugMessage());
                    }
                }
        );
        // [END android_playbilling_queryproductdetails_java]

        notifyProductDetailsLoaded();
    }

    // -----------------------------------------
    // RETURN ALL BASE PLANS
    // -----------------------------------------
    private void notifyProductDetailsLoaded() {
        if (productDetailsListener == null || productDetails == null) {
            return;
        }

        List<ProductDetails.SubscriptionOfferDetails> allOffers = productDetails.getSubscriptionOfferDetails();

        List<ProductDetails.SubscriptionOfferDetails> basePlans = new ArrayList<>();

        if (allOffers != null) {
            for (ProductDetails.SubscriptionOfferDetails offer : allOffers) {

                // Only show base plans, excluding promotional offers.
                if (offer.getOfferId() == null) {
                    basePlans.add(offer);
                }
            }
        }

        productDetailsListener.onProductDetailsLoaded(basePlans);
    }

    private void notifyProductDetailsFailed(String message) {
        if (productDetailsListener != null) {
            productDetailsListener.onProductDetailsFailed(message);
        }
    }

    // -----------------------------------------
    // LAUNCH SUBSCRIPTION
    // -----------------------------------------
    public void launchSubscription(Activity activity, String offerToken) {
        if (!billingClient.isReady()) {
            Log.e(TAG, "Billing client is not ready");
            initialize();
            return;
        }

        if (productDetails == null) {
            Log.e(TAG, "Product details not loaded");
            queryProductDetails();
            return;
        }

        BillingFlowParams.ProductDetailsParams productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(productDetails).setOfferToken(offerToken).build();

        BillingFlowParams billingFlowParams = BillingFlowParams.newBuilder().setProductDetailsParamsList(Collections.singletonList(productDetailsParams)).build();

        BillingResult result = billingClient.launchBillingFlow(activity, billingFlowParams);

        if (result.getResponseCode() != BillingResponseCode.OK) {
            Log.e(TAG, "Unable to launch billing flow: " + result.getDebugMessage());
        }
    }


    // -----------------------------------------
    // PURCHASE UPDATES
    // -----------------------------------------

    @Override
    public void onPurchasesUpdated(@NonNull BillingResult billingResult, @Nullable List<Purchase> purchases) {
        if (billingResult.getResponseCode() == BillingResponseCode.OK && purchases != null) {
            for (Purchase purchase : purchases) {
                processPurchase(purchase);
            }

            queryPurchasesAsync();

        } else if (billingResult.getResponseCode() == BillingResponseCode.USER_CANCELED) {
            Log.d(TAG, "Purchase cancelled by user");
        } else {
            Log.e(TAG, "Purchase error: " + billingResult.getDebugMessage());
        }
    }


    // -----------------------------------------
    // PROCESS PURCHASE
    // -----------------------------------------

    private void processPurchase(Purchase purchase) {
        if (purchase.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {

            /*
             * Send purchase token to your Node.js backend.
             *
             * Verify using Google Play Developer API.
             *
             * Only after successful verification:
             * 1. Activate subscription.
             * 2. Acknowledge purchase.
             */

            if (!purchase.isAcknowledged()) {
                acknowledgePurchase(purchase);
            }
        } else if (purchase.getPurchaseState() == Purchase.PurchaseState.PENDING) {
            Log.d(TAG, "Purchase is pending");
        }
    }

    public void acknowledgePurchase(Purchase purchase) {
        // [START android_playbilling_acknowledge_java]
            if (!purchase.isAcknowledged()) {
            AcknowledgePurchaseParams acknowledgePurchaseParams = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.getPurchaseToken()).build();

            billingClient.acknowledgePurchase(acknowledgePurchaseParams, (billingResult -> {
                if (billingResult.getResponseCode() == BillingResponseCode.OK) {
                    Log.d(TAG, "Purchase acknowledged");
                } else {
                    Log.e(TAG, "Acknowledgment failed: " + billingResult.getDebugMessage());
                }
            }));
        }
    }

    // -----------------------------------------
    // BILLING CONFIG
    // -----------------------------------------
    public void getBillingConfigAsync() {

        if (!billingClient.isReady()) {
            return;
        }

        GetBillingConfigParams getBillingConfigParams = GetBillingConfigParams.newBuilder().build();
        billingClient.getBillingConfigAsync(
                getBillingConfigParams,
                (billingResult, billingConfig) -> {
                    if (billingResult.getResponseCode() == BillingResponseCode.OK && billingConfig != null) {
                        String countryCode = billingConfig.getCountryCode();
                    } else {
                        // TODO: Handle errors
                    }
                });
    }

    // -----------------------------------------
    // CHANGE SUBSCRIPTION PLAN
    // -----------------------------------------
    public void changeSubscriptionPlan(Activity activity, String oldPurchaseToken, String newOfferToken) {
        if (!billingClient.isReady() || productDetails == null) {
            return;
        }


        ProductDetailsParams productDetailsParams = ProductDetailsParams.newBuilder().setProductDetails(productDetails).setOfferToken(newOfferToken).build();

        BillingFlowParams billingFlowParams = BillingFlowParams.newBuilder()
                .setSubscriptionUpdateParams(
                        BillingFlowParams.SubscriptionUpdateParams.newBuilder().setOldPurchaseToken(oldPurchaseToken).build()
                ).setProductDetailsParamsList(ImmutableList.of(productDetailsParams))
                .build();

        billingClient.launchBillingFlow(activity, billingFlowParams);
    }

    // -----------------------------------------
    // IN-APP MESSAGING
    // -----------------------------------------
    public void inAppMessaging(Activity activity) {
        if (!billingClient.isReady()) {
            return;
        }

        InAppMessageParams inAppMessageParams = InAppMessageParams.newBuilder().addInAppMessageCategoryToShow(InAppMessageParams.InAppMessageCategoryId.TRANSACTIONAL).build();

        billingClient.showInAppMessages(activity, inAppMessageParams, (inAppMessageResult) -> {
            if (inAppMessageResult.getResponseCode() == InAppMessageResult.InAppMessageResponseCode.NO_ACTION_NEEDED) {
                // an in-app message was already displayed within the last day
                Log.d(TAG, "No in-app message needed");
            }
        });
    }

    // -----------------------------------------
    // GETTERS
    // -----------------------------------------
    public boolean isReady() {
        return billingClient.isReady();
    }

    public ProductDetails getProductDetails() {
        return productDetails;
    }

    // -----------------------------------------
    // DISCONNECT
    // -----------------------------------------
    public void disconnect() {
        if (billingClient != null) {
            billingClient.endConnection();
            isConnecting = false;
        }
    }



}
