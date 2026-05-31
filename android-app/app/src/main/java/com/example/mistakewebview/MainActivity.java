package com.example.mistakewebview;

import android.annotation.SuppressLint;
import android.animation.ValueAnimator;
import android.Manifest;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ClipData;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import androidx.core.content.res.ResourcesCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.FileOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class MainActivity extends ComponentActivity {
    private static final String API_BASE_URL = BuildConfig.API_BASE_URL;
    private static final int REQUEST_PICK_IMAGE = 1001;
    private static final int REQUEST_PICK_CREATE_IMAGE = 1002;
    private static final int MAX_CREATE_IMAGES = 9;
    private static final int GREEN_PRIMARY = Color.rgb(22, 163, 74);
    private static final int GREEN_DARK = Color.rgb(21, 128, 61);
    private static final int GREEN_SOFT = Color.rgb(220, 252, 231);
    private static final int GREEN_BORDER = Color.rgb(187, 247, 208);
    private static final int GREEN_MUTED = Color.rgb(240, 253, 244);
    private static final int MINT_ACCENT = Color.rgb(45, 212, 191);
    private static final int SKY_ACCENT = Color.rgb(14, 165, 233);
    private static final int WARM_ACCENT = Color.rgb(245, 158, 11);
    private static final int BLUE = GREEN_PRIMARY;
    private static final int TEXT_PRIMARY = Color.rgb(31, 41, 55);
    private static final int TEXT_SECONDARY = Color.rgb(107, 114, 128);
    private static final int SURFACE = Color.rgb(247, 252, 248);
    private static final int CARD_BACKGROUND = Color.WHITE;
    private static final int BORDER = Color.rgb(209, 250, 229);
    private static final int DANGER = Color.rgb(220, 38, 38);
    private static final int WARNING = Color.rgb(234, 88, 12);
    private static final int ERROR = Color.rgb(185, 28, 28);
    private static final String[] MISTAKE_SORT_LABELS = {
            "最新创建",
            "最早创建",
            "遗忘概率最高",
            "错误次数最多",
            "复习次数最少"
    };
    private static final String[] MISTAKE_SORT_VALUES = {
            "newest",
            "oldest",
            "forgetting_desc",
            "mistake_desc",
            "review_asc"
    };
    private static final String[] FORGETTING_FILTER_LABELS = {
            "全部遗忘概率",
            "遗忘概率 ≥ 50%",
            "遗忘概率 ≥ 70%",
            "遗忘概率 ≥ 90%"
    };
    private static final String[] FORGETTING_FILTER_VALUES = {
            "",
            "0.5",
            "0.7",
            "0.9"
    };
    private static final String[] DIFFICULTY_LABELS = {
            "简单",
            "一般",
            "困难"
    };
    private static final String[] DIFFICULTY_VALUES = {
            "easy",
            "normal",
            "hard"
    };

    private enum NavTab {
        PROFILE,
        REVIEW,
        NOTEBOOKS
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private ApiClient apiClient;
    private boolean showingHome;
    private boolean showingNotebookList;
    private boolean showingMistakeList;
    private boolean showingMistakeDetail;
    private boolean showingAddMistake;
    private boolean showingEditMistake;
    private boolean showingReviewRecommendations;
    private boolean showingReminderSettings;
    private boolean showingStatsOverview;
    private boolean showingRegister;
    private boolean returnToReviewRecommendations;
    private boolean returnToProfile;
    private boolean pendingOpenReviewRecommendations;
    private Notebook currentNotebook;
    private int currentMistakeId = -1;
    private int pendingImageUploadMistakeId = -1;
    private TextView pendingImageUploadStatus;
    private Button pendingImageUploadButton;
    private String pendingImageUploadButtonText = "上传图片";
    private Uri pendingCreateMistakeImageUri;
    private TextView pendingCreateImageStatus;
    private Button pendingCreateImageButton;
    private final List<PendingMistakeImage> pendingCreateMistakeImages = new ArrayList<>();
    private LinearLayout pendingCreateImagePreviewList;
    private EditText pendingCreateTitleInput;
    private EditText pendingCreateContentInput;
    private Uri pendingCreateCameraImageUri;
    private File pendingCreateCameraImageFile;
    private Uri pendingCameraImageUri;
    private File pendingCameraImageFile;
    private ActivityResultLauncher<Uri> takePictureLauncher;
    private ActivityResultLauncher<Uri> takeCreatePictureLauncher;
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        takePictureLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                this::handleCameraResult
        );
        takeCreatePictureLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                this::handleCreateCameraResult
        );
        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (Boolean.TRUE.equals(granted)) {
                        ReminderScheduler.applySavedSchedule(this);
                        Toast.makeText(this, "通知权限已开启", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "未开启通知权限，提醒可能无法弹出", Toast.LENGTH_SHORT).show();
                    }
                }
        );
        apiClient = new ApiClient(this);
        handleLaunchIntent(getIntent());
        showStartupLoading();
        checkLoginState();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchIntent(intent);
        if (pendingOpenReviewRecommendations) {
            showStartupLoading();
            checkLoginState();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_CREATE_IMAGE) {
            handleCreateImagePickResult(resultCode, data);
            return;
        }

        if (requestCode != REQUEST_PICK_IMAGE) {
            return;
        }

        if (resultCode != RESULT_OK || data == null) {
            pendingImageUploadMistakeId = -1;
            clearPendingImageUploadViews();
            return;
        }

        int mistakeId = pendingImageUploadMistakeId;
        pendingImageUploadMistakeId = -1;
        if (mistakeId <= 0) {
            Toast.makeText(this, "无法识别当前错题", Toast.LENGTH_SHORT).show();
            clearPendingImageUploadViews();
            return;
        }

        List<CreateImageEditRequest> editRequests = new ArrayList<>();
        ClipData clipData = data.getClipData();
        if (clipData != null) {
            for (int index = 0; index < clipData.getItemCount(); index++) {
                editRequests.add(new CreateImageEditRequest(
                        clipData.getItemAt(index).getUri(),
                        "上传图片",
                        null
                ));
            }
        } else if (data.getData() != null) {
            editRequests.add(new CreateImageEditRequest(data.getData(), "上传图片", null));
        }

        if (editRequests.isEmpty()) {
            clearPendingImageUploadViews();
            return;
        }

        startUploadImageEditQueue(
                mistakeId,
                editRequests,
                pendingImageUploadStatus,
                pendingImageUploadButton
        );
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (showingEditMistake) {
            if (currentMistakeId > 0) {
                showMistakeDetailPage(currentMistakeId, returnToReviewRecommendations, returnToProfile);
            } else if (currentNotebook != null) {
                showMistakeListPage(currentNotebook);
            } else if (returnToReviewRecommendations) {
                showReviewRecommendationsPage();
            } else {
                showNotebookListPage();
            }
            return;
        }
        if (showingAddMistake) {
            clearPendingCreateMistakeImage();
            if (currentNotebook != null) {
                showMistakeListPage(currentNotebook);
            } else {
                showNotebookListPage();
            }
            return;
        }
        if (showingMistakeDetail) {
            if (returnToProfile) {
                showHomePage();
            } else if (returnToReviewRecommendations) {
                showReviewRecommendationsPage();
            } else if (currentNotebook != null) {
                showMistakeListPage(currentNotebook);
            } else {
                showNotebookListPage();
            }
            return;
        }
        if (showingMistakeList) {
            showNotebookListPage();
            return;
        }
        if (showingReviewRecommendations) {
            super.onBackPressed();
            return;
        }
        if (showingReminderSettings) {
            showHomePage();
            return;
        }
        if (showingStatsOverview) {
            showHomePage();
            return;
        }
        if (showingRegister) {
            showLoginPage();
            return;
        }
        if (showingNotebookList) {
            showReviewRecommendationsPage();
            return;
        }
        super.onBackPressed();
    }

    private void handleLaunchIntent(Intent intent) {
        pendingOpenReviewRecommendations = intent != null
                && intent.getBooleanExtra(ReminderScheduler.EXTRA_OPEN_REVIEW_RECOMMENDATIONS, false);
    }

    private void showInitialPageAfterLogin() {
        if (pendingOpenReviewRecommendations) {
            pendingOpenReviewRecommendations = false;
            showReviewRecommendationsPage();
        } else {
            showReviewRecommendationsPage();
        }
    }

    private void showHomePage() {
        showingHome = true;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        returnToProfile = false;
        currentNotebook = null;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(14));

        TextView title = pageTitle("我的");
        root.addView(title, matchWrap());

        TextView status = statusText("正在加载账号资料...");
        root.addView(status, marginParams(-1, -2, 0, dp(12), 0, dp(12)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout profileContainer = new LinearLayout(this);
        profileContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(profileContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        setContentViewWithBottomNav(root, NavTab.PROFILE);
        loadProfile(status, profileContainer);
    }

    private void loadProfile(TextView status, LinearLayout profileContainer) {
        status.setText("正在加载账号资料...");
        status.setTextColor(TEXT_SECONDARY);
        profileContainer.removeAllViews();

        executor.execute(() -> {
            try {
                ProfileOverview profile = apiClient.getProfile();
                runOnMain(() -> renderProfile(profile, status, profileContainer));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(ERROR);
                });
            }
        });
    }

    private void renderProfile(
            ProfileOverview profile,
            TextView status,
            LinearLayout profileContainer
    ) {
        profileContainer.removeAllViews();
        status.setText("欢迎回来，" + profile.username);
        status.setTextColor(TEXT_SECONDARY);

        LinearLayout accountCard = new LinearLayout(this);
        accountCard.setOrientation(LinearLayout.HORIZONTAL);
        accountCard.setGravity(Gravity.CENTER_VERTICAL);
        accountCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        applyCardStyle(accountCard);

        TextView avatar = text(profile.username.isEmpty() ? "来" : profile.username.substring(0, 1), 24, Color.WHITE);
        avatar.setGravity(Gravity.CENTER);
        avatar.setTypeface(null, android.graphics.Typeface.BOLD);
        avatar.setBackground(roundedBackground(GREEN_PRIMARY, GREEN_PRIMARY, 16));
        accountCard.addView(avatar, new LinearLayout.LayoutParams(dp(56), dp(56)));

        LinearLayout accountText = new LinearLayout(this);
        accountText.setOrientation(LinearLayout.VERTICAL);
        TextView username = text(profile.username.isEmpty() ? "未命名用户" : profile.username, 21, TEXT_PRIMARY);
        username.setTypeface(null, android.graphics.Typeface.BOLD);
        accountText.addView(username, matchWrap());
        TextView streak = text(
                "连续学习 " + profile.streakDays + " 天 · 今日待复习 " + profile.todayTaskCount + " 道",
                14,
                TEXT_SECONDARY
        );
        accountText.addView(streak, marginParams(-1, -2, 0, dp(5), 0, 0));
        LinearLayout.LayoutParams accountTextParams = new LinearLayout.LayoutParams(0, -2, 1f);
        accountTextParams.setMargins(dp(14), 0, 0, 0);
        accountCard.addView(accountText, accountTextParams);
        profileContainer.addView(accountCard, marginParams(-1, -2, 0, 0, 0, dp(12)));

        profileContainer.addView(sectionBlock(
                "今日任务",
                "待复习 " + profile.todayTaskCount + " 道\n已复习 " + profile.todayReviewCount + " 次"
        ), marginParams(-1, -2, 0, 0, 0, dp(10)));
        profileContainer.addView(sectionBlock(
                "总复习进度",
                profile.totalReviewProgress + "%\n已复习 " + profile.reviewedMistakeCount + " / " + profile.mistakeCount + " 道"
        ), marginParams(-1, -2, 0, 0, 0, dp(10)));
        profileContainer.addView(sectionBlock(
                "重点题",
                profile.favoriteCount + " 道\n可在这里集中回看"
        ), marginParams(-1, -2, 0, 0, 0, dp(12)));

        TextView favoriteTitle = text("我的重点题", 18, TEXT_PRIMARY);
        favoriteTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        profileContainer.addView(favoriteTitle, marginParams(-1, -2, 0, 0, 0, dp(8)));
        if (profile.favoriteMistakes.isEmpty()) {
            profileContainer.addView(sectionBlock("重点题", "还没有收藏重点题"),
                    marginParams(-1, -2, 0, 0, 0, dp(12)));
        } else {
            for (Mistake mistake : profile.favoriteMistakes) {
                profileContainer.addView(
                        profileFavoriteRow(mistake),
                        marginParams(-1, -2, 0, 0, 0, dp(10))
                );
            }
        }

        profileContainer.addView(homeActionRow(
                "复习提醒设置",
                "设置每日复习通知时间",
                TEXT_PRIMARY,
                view -> showReminderSettingsPage()
        ), marginParams(-1, -2, 0, dp(2), 0, dp(10)));
        profileContainer.addView(homeActionRow(
                "学习统计",
                "查看错题和复习数据",
                TEXT_PRIMARY,
                view -> showStatsOverviewPage()
        ), marginParams(-1, -2, 0, 0, 0, dp(10)));
        profileContainer.addView(homeActionRow(
                "退出登录",
                "退出当前账号",
                ERROR,
                view -> confirmLogout()
        ), marginParams(-1, -2, 0, 0, 0, 0));
    }

    private View profileFavoriteRow(Mistake mistake) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyCardStyle(row);
        row.setClickable(true);
        row.setOnClickListener(view -> showMistakeDetailFromProfile(mistake.id));

        TextView title = text(mistake.title.isEmpty() ? "未命名错题" : mistake.title, 17, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(title, matchWrap());

        TextView meta = text(mistakeMeta(mistake), 13, TEXT_SECONDARY);
        row.addView(meta, marginParams(-1, -2, 0, dp(6), 0, 0));
        return row;
    }

    private void checkLoginState() {
        executor.execute(() -> {
            try {
                apiClient.getMe();
                runOnMain(this::showInitialPageAfterLogin);
            } catch (ApiException | IOException | JSONException ignored) {
                runOnMain(this::showLoginPage);
            }
        });
    }

    private void showStartupLoading() {
        LinearLayout root = baseRoot();
        root.setGravity(Gravity.CENTER);

        ImageView cover = new ImageView(this);
        cover.setImageResource(R.drawable.cover);
        cover.setAdjustViewBounds(true);
        root.addView(cover, marginParams(dp(96), dp(96), 0, 0, 0, dp(18)));

        ProgressBar progressBar = new ProgressBar(this);
        root.addView(progressBar);

        TextView message = text("正在检查登录状态...", 16, TEXT_SECONDARY);
        message.setGravity(Gravity.CENTER);
        root.addView(message, marginParams(-1, -2, 0, dp(16), 0, 0));

        setContentView(root);
    }

    private void showLoginPage() {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = null;
        currentMistakeId = -1;
        LinearLayout root = baseRoot();
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(56), dp(24), dp(24));

        TextView title = text("来忆题", 28, GREEN_DARK);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView subtitle = text("登录后查看你的错题本", 15, TEXT_SECONDARY);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, marginParams(-1, -2, 0, dp(8), 0, dp(28)));

        EditText usernameInput = input("用户名", InputType.TYPE_CLASS_TEXT);
        usernameInput.setSingleLine(true);
        usernameInput.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        root.addView(usernameInput, marginParams(-1, dp(52), 0, 0, 0, dp(12)));

        EditText passwordInput = input(
                "密码",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );
        passwordInput.setSingleLine(true);
        passwordInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        root.addView(passwordInput, marginParams(-1, dp(52), 0, 0, 0, dp(16)));

        Button loginButton = new Button(this);
        loginButton.setText("登录");
        stylePrimaryButton(loginButton);
        root.addView(loginButton, marginParams(-1, dp(52), 0, 0, 0, dp(12)));

        Button registerEntryButton = new Button(this);
        registerEntryButton.setText("没有账号？注册");
        styleSecondaryButton(registerEntryButton);
        registerEntryButton.setOnClickListener(view -> showRegisterPage());
        root.addView(registerEntryButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        ProgressBar progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, marginParams(-2, -2, 0, dp(4), 0, dp(8)));

        TextView errorText = text("", 14, ERROR);
        errorText.setGravity(Gravity.CENTER);
        root.addView(errorText, matchWrap());

        loginButton.setOnClickListener(view -> {
            String username = usernameInput.getText().toString().trim();
            String password = passwordInput.getText().toString();

            if (username.isEmpty()) {
                errorText.setText("请输入用户名");
                return;
            }
            if (password.isEmpty()) {
                errorText.setText("请输入密码");
                return;
            }

            loginButton.setEnabled(false);
            usernameInput.setEnabled(false);
            passwordInput.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);
            errorText.setText("登录中...");

            executor.execute(() -> {
                try {
                    apiClient.login(username, password);
                    runOnMain(this::showInitialPageAfterLogin);
                } catch (ApiException | IOException | JSONException exception) {
                    runOnMain(() -> {
                        loginButton.setEnabled(true);
                        usernameInput.setEnabled(true);
                        passwordInput.setEnabled(true);
                        progressBar.setVisibility(View.GONE);
                        errorText.setText(readableMessage(exception));
                    });
                }
            });
        });

        setContentView(root);
    }

    private void showRegisterPage() {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = true;
        returnToReviewRecommendations = false;
        currentNotebook = null;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(44), dp(24), dp(24));

        TextView title = text("来忆题", 28, GREEN_DARK);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView subtitle = text("注册账号，开始整理你的错题", 15, TEXT_SECONDARY);
        subtitle.setGravity(Gravity.CENTER);
        root.addView(subtitle, marginParams(-1, -2, 0, dp(8), 0, dp(28)));

        EditText usernameInput = input("用户名", InputType.TYPE_CLASS_TEXT);
        usernameInput.setSingleLine(true);
        usernameInput.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        root.addView(usernameInput, marginParams(-1, dp(52), 0, 0, 0, dp(12)));

        EditText passwordInput = input(
                "密码（至少 6 位）",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );
        passwordInput.setSingleLine(true);
        passwordInput.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        root.addView(passwordInput, marginParams(-1, dp(52), 0, 0, 0, dp(12)));

        EditText confirmPasswordInput = input(
                "确认密码",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        );
        confirmPasswordInput.setSingleLine(true);
        confirmPasswordInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        root.addView(confirmPasswordInput, marginParams(-1, dp(52), 0, 0, 0, dp(16)));

        Button registerButton = new Button(this);
        registerButton.setText("注册");
        stylePrimaryButton(registerButton);
        root.addView(registerButton, marginParams(-1, dp(52), 0, 0, 0, dp(12)));

        Button backLoginButton = new Button(this);
        backLoginButton.setText("返回登录");
        styleSecondaryButton(backLoginButton);
        backLoginButton.setOnClickListener(view -> showLoginPage());
        root.addView(backLoginButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        ProgressBar progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, marginParams(-2, -2, 0, dp(4), 0, dp(8)));

        TextView errorText = text("", 14, ERROR);
        errorText.setGravity(Gravity.CENTER);
        root.addView(errorText, matchWrap());

        registerButton.setOnClickListener(view -> {
            String username = usernameInput.getText().toString().trim();
            String password = passwordInput.getText().toString();
            String confirmPassword = confirmPasswordInput.getText().toString();

            if (username.isEmpty()) {
                errorText.setText("请输入用户名");
                return;
            }
            if (password.isEmpty()) {
                errorText.setText("请输入密码");
                return;
            }
            if (password.length() < 6) {
                errorText.setText("密码至少 6 位");
                return;
            }
            if (!password.equals(confirmPassword)) {
                errorText.setText("两次输入的密码不一致");
                return;
            }

            registerButton.setEnabled(false);
            backLoginButton.setEnabled(false);
            usernameInput.setEnabled(false);
            passwordInput.setEnabled(false);
            confirmPasswordInput.setEnabled(false);
            progressBar.setVisibility(View.VISIBLE);
            errorText.setTextColor(TEXT_SECONDARY);
            errorText.setText("注册中...");

            executor.execute(() -> {
                try {
                    apiClient.register(username, password);
                    apiClient.login(username, password);
                    runOnMain(() -> {
                        Toast.makeText(this, "注册成功", Toast.LENGTH_SHORT).show();
                        showInitialPageAfterLogin();
                    });
                } catch (ApiException | IOException | JSONException exception) {
                    runOnMain(() -> {
                        registerButton.setEnabled(true);
                        backLoginButton.setEnabled(true);
                        usernameInput.setEnabled(true);
                        passwordInput.setEnabled(true);
                        confirmPasswordInput.setEnabled(true);
                        progressBar.setVisibility(View.GONE);
                        errorText.setTextColor(ERROR);
                        errorText.setText(readableMessage(exception));
                    });
                }
            });
        });

        setContentView(root);
    }

    private void showNotebookListPage() {
        showingHome = false;
        showingNotebookList = true;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        returnToProfile = false;
        currentNotebook = null;
        currentMistakeId = -1;
        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(14));

        Button backButton = new Button(this);
        backButton.setText("返回我的");
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> showHomePage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = pageTitle("我的错题本");
        root.addView(title, matchWrap());

        TextView status = statusText("正在加载错题本...");
        root.addView(status, marginParams(-1, -2, 0, dp(12), 0, dp(12)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(listContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        Button retryButton = new Button(this);
        retryButton.setText("重新加载");
        styleSecondaryButton(retryButton);
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        Button createNotebookButton = new Button(this);
        createNotebookButton.setText("新建错题本");
        stylePrimaryButton(createNotebookButton);
        createNotebookButton.setOnClickListener(view -> showNotebookNameDialog(
                "新建错题本",
                "",
                this::createNotebook
        ));
        root.addView(createNotebookButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        View.OnClickListener loadAction = view -> loadNotebooks(status, listContainer, retryButton);
        retryButton.setOnClickListener(loadAction);
        setContentViewWithBottomNav(root, NavTab.NOTEBOOKS);
        loadNotebooks(status, listContainer, retryButton);
    }

    private void loadNotebooks(TextView status, LinearLayout listContainer, Button retryButton) {
        status.setText("正在加载错题本...");
        status.setTextColor(TEXT_SECONDARY);
        retryButton.setVisibility(View.GONE);
        listContainer.removeAllViews();

        executor.execute(() -> {
            try {
                List<Notebook> notebooks = apiClient.getNotebooks();
                runOnMain(() -> renderNotebooks(notebooks, status, listContainer, retryButton));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(ERROR);
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void renderNotebooks(
            List<Notebook> notebooks,
            TextView status,
            LinearLayout listContainer,
            Button retryButton
    ) {
        retryButton.setVisibility(View.GONE);
        listContainer.removeAllViews();

        if (notebooks.isEmpty()) {
            status.setText("暂无错题本，点击新建开始学习");
            status.setTextColor(TEXT_SECONDARY);
            return;
        }

        status.setText("共 " + notebooks.size() + " 个错题本");
        status.setTextColor(TEXT_SECONDARY);
        for (Notebook notebook : notebooks) {
            listContainer.addView(notebookRow(notebook), marginParams(-1, -2, 0, 0, 0, dp(10)));
        }
    }

    private View notebookRow(Notebook notebook) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyCardStyle(row);
        row.setClickable(true);
        row.setOnClickListener(view -> showMistakeListPage(notebook));

        TextView name = text(notebook.name.isEmpty() ? "未命名错题本" : notebook.name, 18, TEXT_PRIMARY);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(name, matchWrap());

        TextView meta = text("ID " + notebook.id, 13, TEXT_SECONDARY);
        row.addView(meta, marginParams(-1, -2, 0, dp(6), 0, 0));

        TextView masteryText = text("掌握度加载中...", 13, TEXT_SECONDARY);
        row.addView(masteryText, marginParams(-1, -2, 0, dp(6), 0, 0));
        loadNotebookMastery(notebook.id, masteryText);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button editButton = new Button(this);
        editButton.setText("编辑");
        styleSecondaryButton(editButton);
        editButton.setOnClickListener(view -> showNotebookNameDialog(
                "编辑错题本",
                displayNotebookName(notebook),
                newName -> updateNotebook(notebook.id, newName)
        ));
        actions.addView(editButton, new LinearLayout.LayoutParams(
                0,
                dp(44),
                1f
        ));

        Button deleteButton = new Button(this);
        deleteButton.setText("删除");
        styleDangerButton(deleteButton);
        deleteButton.setOnClickListener(view -> confirmDeleteNotebook(notebook));
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(
                0,
                dp(44),
                1f
        );
        deleteParams.setMargins(dp(10), 0, 0, 0);
        actions.addView(deleteButton, deleteParams);
        row.addView(actions, marginParams(-1, dp(44), 0, dp(10), 0, 0));
        return row;
    }

    private View homeActionRow(
            String title,
            String subtitle,
            int titleColor,
            View.OnClickListener listener
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(16), dp(16), dp(16));
        applyCardStyle(row);
        row.setClickable(true);
        row.setOnClickListener(listener);

        LinearLayout textContainer = new LinearLayout(this);
        textContainer.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = text(title, 18, titleColor);
        titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        textContainer.addView(titleView, matchWrap());

        TextView subtitleView = text(subtitle, 14, TEXT_SECONDARY);
        textContainer.addView(subtitleView, marginParams(-1, -2, 0, dp(6), 0, 0));

        row.addView(textContainer, new LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                1f
        ));

        TextView arrow = text(">", 20, TEXT_SECONDARY);
        arrow.setGravity(Gravity.CENTER);
        row.addView(arrow, new LinearLayout.LayoutParams(
                dp(28),
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        return row;
    }

    private View statsCard(String label, String value, String subtitle) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyCardStyle(card);

        TextView labelView = text(label, 14, GREEN_DARK);
        labelView.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(labelView, matchWrap());

        TextView valueView = text(value, 28, TEXT_PRIMARY);
        valueView.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(valueView, marginParams(-1, -2, 0, dp(4), 0, 0));

        TextView subtitleView = text(subtitle, 13, TEXT_SECONDARY);
        card.addView(subtitleView, marginParams(-1, -2, 0, dp(4), 0, 0));
        return card;
    }

    private void loadNotebookMastery(int notebookId, TextView masteryText) {
        masteryText.setText("掌握度加载中...");
        masteryText.setTextColor(TEXT_SECONDARY);

        executor.execute(() -> {
            try {
                NotebookMastery mastery = apiClient.getNotebookMastery(notebookId);
                runOnMain(() -> {
                    masteryText.setText(notebookMasteryText(mastery));
                    masteryText.setTextColor(TEXT_SECONDARY);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    masteryText.setText("掌握度暂无");
                    masteryText.setTextColor(TEXT_SECONDARY);
                });
            }
        });
    }

    private void showNotebookNameDialog(
            String title,
            String initialName,
            NotebookNameCallback callback
    ) {
        EditText nameInput = input("错题本名称", InputType.TYPE_CLASS_TEXT);
        nameInput.setSingleLine(true);
        nameInput.setText(initialName);
        nameInput.setSelectAllOnFocus(true);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(20);
        container.setPadding(padding, dp(8), padding, 0);
        container.addView(nameInput, marginParams(-1, dp(52), 0, 0, 0, 0));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(container)
                .setNegativeButton("取消", null)
                .setPositiveButton("保存", null)
                .create();
        dialog.setOnShowListener(dialogInterface -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String name = nameInput.getText().toString().trim();
                    if (name.isEmpty()) {
                        nameInput.setError("名称不能为空");
                        return;
                    }
                    dialog.dismiss();
                    callback.onNameConfirmed(name);
                }));
        dialog.show();
    }

    private void createNotebook(String name) {
        executor.execute(() -> {
            try {
                apiClient.createNotebook(name);
                runOnMain(() -> {
                    Toast.makeText(this, "创建成功", Toast.LENGTH_SHORT).show();
                    showNotebookListPage();
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> Toast.makeText(
                        this,
                        readableMessage(exception),
                        Toast.LENGTH_SHORT
                ).show());
            }
        });
    }

    private void updateNotebook(int notebookId, String name) {
        executor.execute(() -> {
            try {
                apiClient.updateNotebook(notebookId, name);
                runOnMain(() -> {
                    Toast.makeText(this, "修改成功", Toast.LENGTH_SHORT).show();
                    showNotebookListPage();
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> Toast.makeText(
                        this,
                        readableMessage(exception),
                        Toast.LENGTH_SHORT
                ).show());
            }
        });
    }

    private void confirmDeleteNotebook(Notebook notebook) {
        new AlertDialog.Builder(this)
                .setMessage("确定要删除这个错题本吗？其中的错题也会被删除。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> deleteNotebook(notebook.id))
                .show();
    }

    private void deleteNotebook(int notebookId) {
        executor.execute(() -> {
            try {
                apiClient.deleteNotebook(notebookId);
                runOnMain(() -> {
                    Toast.makeText(this, "删除成功", Toast.LENGTH_SHORT).show();
                    showNotebookListPage();
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> Toast.makeText(
                        this,
                        readableMessage(exception),
                        Toast.LENGTH_SHORT
                ).show());
            }
        });
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("退出登录")
                .setMessage("确定要退出当前账号吗？")
                .setNegativeButton("取消", null)
                .setPositiveButton("确定", (dialog, which) -> logout())
                .show();
    }

    private void logout() {
        Toast.makeText(this, "正在退出登录...", Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            Exception logoutError = null;
            try {
                apiClient.logout();
            } catch (ApiException | IOException | JSONException exception) {
                logoutError = exception;
                apiClient.logoutClearSession();
            }

            Exception finalLogoutError = logoutError;
            runOnMain(() -> {
                Toast.makeText(
                        this,
                        finalLogoutError == null ? "已退出登录" : "本地登录态已清除，服务端退出请求失败",
                        Toast.LENGTH_SHORT
                ).show();
                pendingOpenReviewRecommendations = false;
                showLoginPage();
            });
        });
    }

    private void showReviewRecommendationsPage() {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = true;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        returnToProfile = false;
        currentNotebook = null;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(14));

        Button backButton = new Button(this);
        backButton.setText("我的");
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> showHomePage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = pageTitle("今日推荐复习");
        root.addView(title, matchWrap());

        Button cardModeButton = new Button(this);
        cardModeButton.setText("刷题卡片");
        stylePrimaryButton(cardModeButton);
        cardModeButton.setOnClickListener(view -> showReviewCardsPage());
        root.addView(cardModeButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        TextView status = statusText("正在加载推荐复习...");
        root.addView(status, marginParams(-1, -2, 0, dp(12), 0, dp(12)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(listContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        Button retryButton = new Button(this);
        retryButton.setText("重新加载");
        styleSecondaryButton(retryButton);
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));
        retryButton.setOnClickListener(view -> loadReviewRecommendations(status, listContainer, retryButton));

        setContentViewWithBottomNav(root, NavTab.REVIEW);
        loadReviewRecommendations(status, listContainer, retryButton);
    }

    private void showReviewCardsPage() {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = true;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        returnToProfile = false;
        currentNotebook = null;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(14));

        Button backButton = new Button(this);
        backButton.setText("推荐列表");
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> showReviewRecommendationsPage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = pageTitle("刷题卡片");
        root.addView(title, matchWrap());

        TextView status = statusText("正在加载刷题卡片...");
        root.addView(status, marginParams(-1, -2, 0, dp(12), 0, dp(12)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout cardContainer = new LinearLayout(this);
        cardContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(cardContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        Button retryButton = new Button(this);
        retryButton.setText("重新加载");
        styleSecondaryButton(retryButton);
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));
        retryButton.setOnClickListener(view -> loadReviewCards(status, cardContainer, retryButton));

        setContentViewWithBottomNav(root, NavTab.REVIEW);
        loadReviewCards(status, cardContainer, retryButton);
    }

    private void showReminderSettingsPage() {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = true;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = null;
        currentMistakeId = -1;

        boolean enabled = ReminderScheduler.isEnabled(this);
        int savedHour = ReminderScheduler.getHour(this);
        int savedMinute = ReminderScheduler.getMinute(this);

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText("返回我的");
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> showHomePage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = pageTitle("复习提醒设置");
        root.addView(title, matchWrap());

        TextView status = statusText(reminderStatusText(enabled, savedHour, savedMinute));
        root.addView(status, marginParams(-1, -2, 0, dp(12), 0, dp(16)));

        Switch reminderSwitch = new Switch(this);
        reminderSwitch.setText("开启每日复习提醒");
        reminderSwitch.setTextSize(16);
        reminderSwitch.setTextColor(TEXT_PRIMARY);
        reminderSwitch.setChecked(enabled);
        root.addView(reminderSwitch, marginParams(-1, dp(56), 0, 0, 0, dp(16)));

        TextView timeLabel = text("提醒时间", 16, TEXT_PRIMARY);
        timeLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(timeLabel, marginParams(-1, -2, 0, 0, 0, dp(8)));

        TimePicker timePicker = new TimePicker(this);
        timePicker.setIs24HourView(true);
        timePicker.setHour(savedHour);
        timePicker.setMinute(savedMinute);
        root.addView(timePicker, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        Button saveButton = new Button(this);
        saveButton.setText("保存");
        stylePrimaryButton(saveButton);
        root.addView(saveButton, marginParams(-1, dp(52), 0, dp(12), 0, 0));

        reminderSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> status.setText(
                reminderStatusText(isChecked, timePicker.getHour(), timePicker.getMinute())
        ));
        timePicker.setOnTimeChangedListener((view, hourOfDay, minute) -> status.setText(
                reminderStatusText(reminderSwitch.isChecked(), hourOfDay, minute)
        ));

        saveButton.setOnClickListener(view -> {
            boolean reminderEnabled = reminderSwitch.isChecked();
            int hour = timePicker.getHour();
            int minute = timePicker.getMinute();
            ReminderScheduler.saveSettings(this, reminderEnabled, hour, minute);

            if (reminderEnabled) {
                ReminderScheduler.scheduleDailyReminder(this);
                if (needsNotificationPermission()) {
                    status.setText("已保存提醒时间，请允许通知权限后提醒会生效");
                    status.setTextColor(TEXT_SECONDARY);
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
                } else {
                    status.setText(reminderStatusText(true, hour, minute));
                    status.setTextColor(TEXT_SECONDARY);
                    Toast.makeText(this, "提醒已开启", Toast.LENGTH_SHORT).show();
                }
            } else {
                ReminderScheduler.cancelReminder(this);
                status.setText(reminderStatusText(false, hour, minute));
                status.setTextColor(TEXT_SECONDARY);
                Toast.makeText(this, "提醒已关闭", Toast.LENGTH_SHORT).show();
            }
        });

        setContentViewWithBottomNav(root, NavTab.PROFILE);
    }

    private void showStatsOverviewPage() {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = true;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = null;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText("返回我的");
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> showHomePage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = pageTitle("学习统计");
        root.addView(title, matchWrap());

        TextView status = statusText("统计数据加载中");
        root.addView(status, marginParams(-1, -2, 0, dp(12), 0, dp(12)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout statsContainer = new LinearLayout(this);
        statsContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(statsContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        Button retryButton = new Button(this);
        retryButton.setText("重新加载");
        styleSecondaryButton(retryButton);
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));
        retryButton.setOnClickListener(view -> loadStatsOverview(status, statsContainer, retryButton));

        setContentViewWithBottomNav(root, NavTab.PROFILE);
        loadStatsOverview(status, statsContainer, retryButton);
    }

    private void loadStatsOverview(
            TextView status,
            LinearLayout statsContainer,
            Button retryButton
    ) {
        status.setText("统计数据加载中");
        status.setTextColor(TEXT_SECONDARY);
        retryButton.setVisibility(View.GONE);
        statsContainer.removeAllViews();

        executor.execute(() -> {
            try {
                StatsOverview stats = apiClient.getStatsOverview();
                runOnMain(() -> renderStatsOverview(stats, status, statsContainer, retryButton));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(ERROR);
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void renderStatsOverview(
            StatsOverview stats,
            TextView status,
            LinearLayout statsContainer,
            Button retryButton
    ) {
        retryButton.setVisibility(View.GONE);
        statsContainer.removeAllViews();
        status.setText("统计数据已更新");
        status.setTextColor(TEXT_SECONDARY);

        statsContainer.addView(statsCard("错题本数量", String.valueOf(stats.notebookCount), "已创建的错题本"),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        statsContainer.addView(statsCard("错题总数", String.valueOf(stats.mistakeCount), "当前账号下的全部错题"),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        statsContainer.addView(statsCard("累计复习次数", String.valueOf(stats.reviewCountTotal), "所有错题的复习次数总和"),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        statsContainer.addView(statsCard("累计错误次数", String.valueOf(stats.mistakeCountTotal), "仍需重点关注的错误记录"),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        statsContainer.addView(statsCard("高遗忘风险错题数", String.valueOf(stats.highRiskCount), "遗忘概率不低于 60%"),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        statsContainer.addView(statsCard(
                "平均掌握度",
                stats.averageMastery + "%",
                "平均遗忘概率 " + formatProbability(stats.averageForgettingProbability)
        ), marginParams(-1, -2, 0, 0, 0, dp(10)));
        statsContainer.addView(statsCard("今日复习次数", String.valueOf(stats.todayReviewCount), "今天已记录的复习反馈"),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        statsContainer.addView(statsCard("本周新增错题数", String.valueOf(stats.weekNewMistakeCount), "本周创建的错题"),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        statsContainer.addView(statsCard("本周复习次数", String.valueOf(stats.weekReviewCount), "本周已记录的复习反馈"),
                marginParams(-1, -2, 0, 0, 0, 0));
    }

    private void loadReviewRecommendations(
            TextView status,
            LinearLayout listContainer,
            Button retryButton
    ) {
        status.setText("正在加载推荐复习...");
        status.setTextColor(TEXT_SECONDARY);
        retryButton.setVisibility(View.GONE);
        listContainer.removeAllViews();

        executor.execute(() -> {
            try {
                List<ReviewRecommendation> recommendations = apiClient.getReviewRecommendations(10);
                runOnMain(() -> renderReviewRecommendations(
                        recommendations,
                        status,
                        listContainer,
                        retryButton
                ));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(ERROR);
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void renderReviewRecommendations(
            List<ReviewRecommendation> recommendations,
            TextView status,
            LinearLayout listContainer,
            Button retryButton
    ) {
        retryButton.setVisibility(View.GONE);
        listContainer.removeAllViews();

        if (recommendations.isEmpty()) {
            status.setText("今天暂无推荐复习错题");
            status.setTextColor(TEXT_SECONDARY);
            return;
        }

        status.setText("共 " + recommendations.size() + " 道推荐复习");
        status.setTextColor(TEXT_SECONDARY);
        for (ReviewRecommendation recommendation : recommendations) {
            listContainer.addView(
                    reviewRecommendationRow(recommendation),
                    marginParams(-1, -2, 0, 0, 0, dp(10))
            );
        }
    }

    private void loadReviewCards(
            TextView status,
            LinearLayout cardContainer,
            Button retryButton
    ) {
        status.setText("正在加载刷题卡片...");
        status.setTextColor(TEXT_SECONDARY);
        retryButton.setVisibility(View.GONE);
        cardContainer.removeAllViews();

        executor.execute(() -> {
            try {
                List<ReviewRecommendation> recommendations = apiClient.getReviewRecommendations(20);
                runOnMain(() -> renderReviewCards(
                        recommendations,
                        status,
                        cardContainer,
                        retryButton
                ));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(ERROR);
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void renderReviewCards(
            List<ReviewRecommendation> recommendations,
            TextView status,
            LinearLayout cardContainer,
            Button retryButton
    ) {
        retryButton.setVisibility(View.GONE);
        cardContainer.removeAllViews();

        if (recommendations.isEmpty()) {
            status.setText("今天暂无推荐复习错题");
            status.setTextColor(TEXT_SECONDARY);
            return;
        }

        renderReviewCard(recommendations, 0, status, cardContainer);
    }

    private void renderReviewCard(
            List<ReviewRecommendation> recommendations,
            int index,
            TextView status,
            LinearLayout cardContainer
    ) {
        cardContainer.removeAllViews();
        if (index >= recommendations.size()) {
            status.setText("本轮刷题完成");
            status.setTextColor(TEXT_SECONDARY);

            LinearLayout doneCard = new LinearLayout(this);
            doneCard.setOrientation(LinearLayout.VERTICAL);
            doneCard.setPadding(dp(18), dp(18), dp(18), dp(18));
            applyCardStyle(doneCard);

            TextView doneTitle = text("本轮完成", 22, GREEN_DARK);
            doneTitle.setTypeface(null, android.graphics.Typeface.BOLD);
            doneCard.addView(doneTitle, matchWrap());

            TextView doneText = text("已记录本轮刷题结果", 15, TEXT_SECONDARY);
            doneCard.addView(doneText, marginParams(-1, -2, 0, dp(8), 0, dp(16)));

            Button reloadButton = new Button(this);
            reloadButton.setText("重新加载推荐");
            stylePrimaryButton(reloadButton);
            reloadButton.setOnClickListener(view -> loadReviewCards(status, cardContainer, reloadButton));
            doneCard.addView(reloadButton, marginParams(-1, dp(48), 0, 0, 0, 0));
            cardContainer.addView(doneCard, marginParams(-1, -2, 0, 0, 0, 0));
            return;
        }

        ReviewRecommendation recommendation = recommendations.get(index);
        status.setText("第 " + (index + 1) + " / " + recommendations.size() + " 题");
        status.setTextColor(TEXT_SECONDARY);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(18));
        applyCardStyle(card);

        TextView title = text(recommendation.title.isEmpty() ? "未命名错题" : recommendation.title, 22, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(title, matchWrap());

        if (recommendation.isFavorite) {
            TextView favorite = text("重点题", 12, WARM_ACCENT);
            favorite.setTypeface(null, android.graphics.Typeface.BOLD);
            card.addView(favorite, marginParams(-1, -2, 0, dp(4), 0, dp(6)));
        }

        if (!recommendation.notebookName.isEmpty()) {
            TextView notebookName = text("错题本：" + recommendation.notebookName, 13, TEXT_SECONDARY);
            card.addView(notebookName, marginParams(-1, -2, 0, dp(8), 0, dp(6)));
        }

        TextView classification = text(
                classificationText(
                        recommendation.chapter,
                        recommendation.knowledgePoint,
                        recommendation.errorTags,
                        recommendation.difficultyLabel,
                        " · "
                ),
                13,
                GREEN_DARK
        );
        card.addView(classification, marginParams(-1, -2, 0, 0, 0, dp(6)));

        if (!recommendation.recommendationReason.isEmpty()) {
            card.addView(
                    recommendationReasonView(recommendation),
                    marginParams(-1, -2, 0, 0, 0, dp(10))
            );
        }

        View questionBlock = sectionBlock("题目", recommendation.title.isEmpty() ? "未命名错题" : recommendation.title);
        questionBlock.setClickable(true);
        card.addView(questionBlock, marginParams(-1, -2, 0, 0, 0, dp(10)));

        if (hasUsableImageReference(recommendation.imageUrl)) {
            LinearLayout imageBlock = new LinearLayout(this);
            imageBlock.setOrientation(LinearLayout.VERTICAL);
            imageBlock.setPadding(dp(16), dp(14), dp(16), dp(14));
            applyCardStyle(imageBlock);

            TextView imageStatus = text("正在加载图片...", 14, TEXT_SECONDARY);
            imageBlock.addView(imageStatus, matchWrap());

            ImageView imageView = new ImageView(this);
            imageView.setAdjustViewBounds(true);
            imageView.setMaxHeight(dp(300));
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setVisibility(View.GONE);
            imageBlock.addView(imageView, marginParams(-1, -2, 0, dp(8), 0, 0));

            card.addView(imageBlock, marginParams(-1, -2, 0, 0, 0, dp(10)));
            loadDetailImage(recommendation.imageUrl, imageView, imageStatus);
        }

        Button revealButton = new Button(this);
        revealButton.setText("显示解析");
        stylePrimaryButton(revealButton);
        card.addView(revealButton, marginParams(-1, dp(48), 0, 0, 0, dp(10)));

        LinearLayout answerBlock = new LinearLayout(this);
        answerBlock.setOrientation(LinearLayout.VERTICAL);
        answerBlock.setPadding(dp(16), dp(14), dp(16), dp(14));
        answerBlock.setBackground(roundedBackground(GREEN_MUTED, GREEN_BORDER, 14));
        answerBlock.setVisibility(View.GONE);

        TextView answerLabel = text("解析/答案", 14, GREEN_DARK);
        answerLabel.setTypeface(null, android.graphics.Typeface.BOLD);
        answerBlock.addView(answerLabel, matchWrap());

        TextView answerText = text(recommendation.content.isEmpty() ? "暂无解析" : recommendation.content, 16, TEXT_PRIMARY);
        answerText.setLineSpacing(dp(2), 1.0f);
        answerBlock.addView(answerText, marginParams(-1, -2, 0, dp(8), 0, dp(14)));

        LinearLayout feedbackActions = new LinearLayout(this);
        feedbackActions.setOrientation(LinearLayout.HORIZONTAL);

        Button rememberedButton = new Button(this);
        rememberedButton.setText("记住了");
        stylePrimaryButton(rememberedButton);
        feedbackActions.addView(rememberedButton, new LinearLayout.LayoutParams(0, dp(48), 1f));

        Button forgotButton = new Button(this);
        forgotButton.setText("没记住");
        styleWarningButton(forgotButton);
        LinearLayout.LayoutParams forgotParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        forgotParams.setMargins(dp(10), 0, 0, 0);
        feedbackActions.addView(forgotButton, forgotParams);
        answerBlock.addView(feedbackActions, matchWrap());

        card.addView(answerBlock, marginParams(-1, -2, 0, 0, 0, dp(10)));

        Button skipButton = new Button(this);
        skipButton.setText("跳过这题");
        styleSecondaryButton(skipButton);
        skipButton.setOnClickListener(view -> renderReviewCard(recommendations, index + 1, status, cardContainer));
        card.addView(skipButton, marginParams(-1, dp(48), 0, 0, 0, 0));

        View.OnClickListener revealAction = view -> {
            answerBlock.setVisibility(View.VISIBLE);
            answerBlock.setAlpha(0f);
            answerBlock.setTranslationY(dp(8));
            answerBlock.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(180)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
            revealButton.setVisibility(View.GONE);
        };
        questionBlock.setOnClickListener(revealAction);
        revealButton.setOnClickListener(revealAction);

        rememberedButton.setOnClickListener(view -> submitCardReviewFeedback(
                recommendations,
                index,
                "remembered",
                status,
                cardContainer,
                rememberedButton,
                forgotButton
        ));
        forgotButton.setOnClickListener(view -> submitCardReviewFeedback(
                recommendations,
                index,
                "forgot",
                status,
                cardContainer,
                rememberedButton,
                forgotButton
        ));

        cardContainer.addView(card, marginParams(-1, -2, 0, 0, 0, 0));
    }

    private void submitCardReviewFeedback(
            List<ReviewRecommendation> recommendations,
            int index,
            String result,
            TextView status,
            LinearLayout cardContainer,
            Button rememberedButton,
            Button forgotButton
    ) {
        ReviewRecommendation recommendation = recommendations.get(index);
        String originalRememberedText = rememberedButton.getText().toString();
        String originalForgotText = forgotButton.getText().toString();
        rememberedButton.setEnabled(false);
        forgotButton.setEnabled(false);
        rememberedButton.setText("记录中...");
        forgotButton.setText("记录中...");
        status.setTextColor(TEXT_SECONDARY);
        status.setText("正在记录复习结果...");

        executor.execute(() -> {
            try {
                apiClient.recordReviewFeedback(recommendation.id, result);
                runOnMain(() -> {
                    Toast.makeText(this, "复习记录已更新", Toast.LENGTH_SHORT).show();
                    renderReviewCard(recommendations, index + 1, status, cardContainer);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    rememberedButton.setEnabled(true);
                    forgotButton.setEnabled(true);
                    rememberedButton.setText(originalRememberedText);
                    forgotButton.setText(originalForgotText);
                    status.setTextColor(ERROR);
                    status.setText(readableMessage(exception));
                });
            }
        });
    }

    private View reviewRecommendationRow(ReviewRecommendation recommendation) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyCardStyle(row);
        row.setClickable(true);
        row.setOnClickListener(view -> showMistakeDetailPage(recommendation.id, true));

        TextView title = text(
                recommendation.title.isEmpty() ? "未命名错题" : recommendation.title,
                18,
                TEXT_PRIMARY
        );
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(title, matchWrap());

        if (recommendation.isFavorite) {
            TextView favorite = text("重点题", 12, WARM_ACCENT);
            favorite.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(favorite, marginParams(-1, -2, 0, dp(3), 0, dp(4)));
        }

        TextView preview = text(previewText(recommendation.content), 14, TEXT_SECONDARY);
        row.addView(preview, marginParams(-1, -2, 0, dp(6), 0, dp(8)));

        if (!recommendation.notebookName.isEmpty()) {
            TextView notebookName = text("错题本：" + recommendation.notebookName, 13, TEXT_SECONDARY);
            row.addView(notebookName, marginParams(-1, -2, 0, 0, 0, dp(6)));
        }

        TextView classification = text(
                classificationText(
                        recommendation.chapter,
                        recommendation.knowledgePoint,
                        recommendation.errorTags,
                        recommendation.difficultyLabel,
                        " · "
                ),
                13,
                GREEN_DARK
        );
        row.addView(classification, marginParams(-1, -2, 0, 0, 0, dp(6)));

        if (!recommendation.recommendationReason.isEmpty()) {
            row.addView(
                    recommendationReasonView(recommendation),
                    marginParams(-1, -2, 0, 0, 0, dp(6))
            );
        }

        TextView meta = text(recommendationMeta(recommendation), 13, TEXT_SECONDARY);
        row.addView(meta, matchWrap());
        return row;
    }

    private void showMistakeListPage(Notebook notebook) {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = true;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        returnToProfile = false;
        currentNotebook = notebook;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(14));

        Button backButton = new Button(this);
        backButton.setText("返回错题本");
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> showNotebookListPage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = pageTitle("错题列表");
        root.addView(title, matchWrap());

        TextView notebookName = text(displayNotebookName(notebook), 15, TEXT_SECONDARY);
        root.addView(notebookName, marginParams(-1, -2, 0, dp(4), 0, dp(10)));

        EditText searchInput = input("搜索题目、解析、章节、知识点或错因", InputType.TYPE_CLASS_TEXT);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        Button searchButton = new Button(this);
        searchButton.setText("搜索");
        stylePrimaryButton(searchButton);
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.addView(searchInput, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams searchButtonParams = new LinearLayout.LayoutParams(dp(88), dp(48));
        searchButtonParams.setMargins(dp(10), 0, 0, 0);
        searchRow.addView(searchButton, searchButtonParams);
        root.addView(searchRow, marginParams(-1, dp(48), 0, dp(2), 0, dp(10)));

        final int[] selectedSortIndex = {0};
        final int[] selectedFilterIndex = {0};
        Button sortButton = new Button(this);
        sortButton.setText("排序：" + MISTAKE_SORT_LABELS[selectedSortIndex[0]]);
        styleSecondaryButton(sortButton);
        Button filterButton = new Button(this);
        filterButton.setText("筛选：" + FORGETTING_FILTER_LABELS[selectedFilterIndex[0]]);
        styleSecondaryButton(filterButton);
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.addView(sortButton, new LinearLayout.LayoutParams(0, dp(46), 1f));
        LinearLayout.LayoutParams filterButtonParams = new LinearLayout.LayoutParams(0, dp(46), 1f);
        filterButtonParams.setMargins(dp(10), 0, 0, 0);
        filterRow.addView(filterButton, filterButtonParams);
        root.addView(filterRow, marginParams(-1, dp(46), 0, 0, 0, dp(10)));

        TextView status = statusText("正在加载错题...");
        root.addView(status, marginParams(-1, -2, 0, dp(12), 0, dp(12)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(listContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        Button addButton = new Button(this);
        addButton.setText("添加错题");
        stylePrimaryButton(addButton);
        addButton.setOnClickListener(view -> showAddMistakePage(notebook));
        root.addView(addButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        Button retryButton = new Button(this);
        retryButton.setText("重新加载");
        styleSecondaryButton(retryButton);
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        View.OnClickListener loadAction = view -> loadMistakes(
                notebook,
                status,
                listContainer,
                retryButton,
                searchInput.getText().toString().trim(),
                MISTAKE_SORT_VALUES[selectedSortIndex[0]],
                FORGETTING_FILTER_VALUES[selectedFilterIndex[0]]
        );
        searchButton.setOnClickListener(loadAction);
        retryButton.setOnClickListener(loadAction);
        sortButton.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle("选择排序")
                .setItems(MISTAKE_SORT_LABELS, (dialog, which) -> {
                    selectedSortIndex[0] = which;
                    sortButton.setText("排序：" + MISTAKE_SORT_LABELS[which]);
                    loadAction.onClick(sortButton);
                })
                .show());
        filterButton.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle("筛选遗忘概率")
                .setItems(FORGETTING_FILTER_LABELS, (dialog, which) -> {
                    selectedFilterIndex[0] = which;
                    filterButton.setText("筛选：" + FORGETTING_FILTER_LABELS[which]);
                    loadAction.onClick(filterButton);
                })
                .show());

        setContentViewWithBottomNav(root, NavTab.NOTEBOOKS);
        loadAction.onClick(searchButton);
    }

    private void loadMistakes(
            Notebook notebook,
            TextView status,
            LinearLayout listContainer,
            Button retryButton,
            String keyword,
            String sort,
            String minForgetting
    ) {
        boolean hasSearchOrFilter = !keyword.isEmpty() || !minForgetting.isEmpty();
        status.setText(hasSearchOrFilter ? "正在查找错题..." : "正在加载错题...");
        status.setTextColor(TEXT_SECONDARY);
        retryButton.setVisibility(View.GONE);
        listContainer.removeAllViews();

        executor.execute(() -> {
            try {
                List<Mistake> mistakes = apiClient.getMistakes(notebook.id, keyword, sort, minForgetting);
                runOnMain(() -> renderMistakes(
                        mistakes,
                        status,
                        listContainer,
                        retryButton,
                        hasSearchOrFilter
                ));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(ERROR);
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void renderMistakes(
            List<Mistake> mistakes,
            TextView status,
            LinearLayout listContainer,
            Button retryButton,
            boolean hasSearchOrFilter
    ) {
        retryButton.setVisibility(View.GONE);
        listContainer.removeAllViews();

        if (mistakes.isEmpty()) {
            status.setText(hasSearchOrFilter ? "没有找到相关错题" : "暂无错题，点击添加第一道错题");
            status.setTextColor(TEXT_SECONDARY);
            return;
        }

        status.setText("共 " + mistakes.size() + " 道错题");
        status.setTextColor(TEXT_SECONDARY);
        for (Mistake mistake : mistakes) {
            listContainer.addView(mistakeRow(mistake), marginParams(-1, -2, 0, 0, 0, dp(10)));
        }
    }

    private View mistakeRow(Mistake mistake) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyCardStyle(row);
        row.setClickable(true);
        row.setOnClickListener(view -> showMistakeDetailPage(mistake.id));

        TextView title = text(mistake.title.isEmpty() ? "未命名错题" : mistake.title, 18, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(title, matchWrap());

        if (mistake.isFavorite) {
            TextView favorite = text("重点题", 12, WARM_ACCENT);
            favorite.setTypeface(null, android.graphics.Typeface.BOLD);
            row.addView(favorite, marginParams(-1, -2, 0, dp(3), 0, dp(4)));
        }

        TextView preview = text(previewText(mistake.content), 14, TEXT_SECONDARY);
        row.addView(preview, marginParams(-1, -2, 0, dp(6), 0, dp(8)));

        TextView classification = text(
                classificationText(
                        mistake.chapter,
                        mistake.knowledgePoint,
                        mistake.errorTags,
                        mistake.difficultyLabel,
                        " · "
                ),
                13,
                GREEN_DARK
        );
        row.addView(classification, marginParams(-1, -2, 0, 0, 0, dp(6)));

        TextView meta = text(mistakeMeta(mistake), 13, TEXT_SECONDARY);
        row.addView(meta, matchWrap());
        return row;
    }

    private void showAddMistakePage(Notebook notebook) {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = true;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = notebook;
        currentMistakeId = -1;
        clearPendingCreateMistakeImage();

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText("返回错题列表");
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> {
            clearPendingCreateMistakeImage();
            showMistakeListPage(notebook);
        });
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = pageTitle("添加错题");
        root.addView(title, matchWrap());

        TextView notebookName = text("错题本：" + displayNotebookName(notebook), 15, TEXT_SECONDARY);
        root.addView(notebookName, marginParams(-1, -2, 0, dp(8), 0, dp(18)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(form, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        EditText titleInput = input("题目", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        titleInput.setMinLines(2);
        titleInput.setGravity(Gravity.TOP | Gravity.START);
        pendingCreateTitleInput = titleInput;
        form.addView(titleInput, marginParams(-1, dp(96), 0, 0, 0, dp(12)));

        EditText contentInput = input("解析/答案（可选）", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        contentInput.setMinLines(5);
        contentInput.setGravity(Gravity.TOP | Gravity.START);
        pendingCreateContentInput = contentInput;
        form.addView(contentInput, marginParams(-1, dp(160), 0, 0, 0, dp(12)));

        EditText chapterInput = input("章节（如：函数与导数）", InputType.TYPE_CLASS_TEXT);
        form.addView(chapterInput, marginParams(-1, dp(52), 0, 0, 0, dp(10)));

        EditText knowledgePointInput = input("知识点（如：二次函数最值）", InputType.TYPE_CLASS_TEXT);
        form.addView(knowledgePointInput, marginParams(-1, dp(52), 0, 0, 0, dp(10)));

        EditText errorTagsInput = input("错因标签（如：审题错误、计算失误）", InputType.TYPE_CLASS_TEXT);
        form.addView(errorTagsInput, marginParams(-1, dp(52), 0, 0, 0, dp(10)));

        Button difficultyButton = difficultySelectorButton("normal");
        form.addView(difficultyButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        TextView imageStatus = text("未添加图片", 14, TEXT_SECONDARY);
        form.addView(imageStatus, marginParams(-1, -2, 0, 0, 0, dp(8)));

        LinearLayout imageActions = new LinearLayout(this);
        imageActions.setOrientation(LinearLayout.HORIZONTAL);

        Button chooseImageButton = new Button(this);
        chooseImageButton.setText("相册多选");
        styleSecondaryButton(chooseImageButton);
        chooseImageButton.setOnClickListener(view -> openCreateImagePicker(imageStatus, chooseImageButton));
        imageActions.addView(chooseImageButton, new LinearLayout.LayoutParams(0, dp(48), 1f));

        Button cameraImageButton = new Button(this);
        cameraImageButton.setText("拍照添加");
        styleSecondaryButton(cameraImageButton);
        LinearLayout.LayoutParams cameraImageParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        cameraImageParams.leftMargin = dp(10);
        imageActions.addView(cameraImageButton, cameraImageParams);
        cameraImageButton.setOnClickListener(view -> openCreateCamera(imageStatus, cameraImageButton));

        form.addView(imageActions, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        LinearLayout imagePreviewList = new LinearLayout(this);
        imagePreviewList.setOrientation(LinearLayout.VERTICAL);
        pendingCreateImagePreviewList = imagePreviewList;
        form.addView(imagePreviewList, matchWrap());
        renderCreateImagePreviews(imageStatus);

        TextView messageText = text("", 14, ERROR);
        form.addView(messageText, matchWrap());

        Button saveButton = new Button(this);
        saveButton.setText("保存");
        stylePrimaryButton(saveButton);
        root.addView(saveButton, marginParams(-1, dp(52), 0, dp(12), 0, 0));

        saveButton.setOnClickListener(view -> {
            String mistakeTitle = titleInput.getText().toString().trim();
            String content = contentInput.getText().toString().trim();
            String chapter = chapterInput.getText().toString().trim();
            String knowledgePoint = knowledgePointInput.getText().toString().trim();
            String errorTags = errorTagsInput.getText().toString().trim();
            String difficulty = normalizeDifficultyValue(String.valueOf(difficultyButton.getTag()));

            if (mistakeTitle.isEmpty()) {
                messageText.setText("题目不能为空");
                return;
            }

            saveButton.setEnabled(false);
            titleInput.setEnabled(false);
            contentInput.setEnabled(false);
            chapterInput.setEnabled(false);
            knowledgePointInput.setEnabled(false);
            errorTagsInput.setEnabled(false);
            difficultyButton.setEnabled(false);
            chooseImageButton.setEnabled(false);
            cameraImageButton.setEnabled(false);
            List<PendingMistakeImage> selectedImages = new ArrayList<>(pendingCreateMistakeImages);
            messageText.setTextColor(TEXT_SECONDARY);
            messageText.setText(selectedImages.isEmpty() ? "保存中..." : "保存并压缩上传图片中...");

            executor.execute(() -> {
                try {
                    int createdMistakeId = apiClient.createMistake(
                            notebook.id,
                            mistakeTitle,
                            content,
                            "",
                            chapter,
                            knowledgePoint,
                            errorTags,
                            difficulty
                    );
                    if (!selectedImages.isEmpty()) {
                        for (PendingMistakeImage image : selectedImages) {
                            try {
                                Uri uploadUri = prepareImageForUpload(image);
                                apiClient.uploadMistakeImage(createdMistakeId, uploadUri);
                            } catch (ApiException | IOException | JSONException uploadException) {
                                runOnMain(() -> {
                                    clearPendingCreateMistakeImage();
                                    Toast.makeText(
                                            this,
                                            "错题已添加，但部分图片上传失败：" + readableMessage(uploadException),
                                            Toast.LENGTH_LONG
                                    ).show();
                                    showMistakeDetailPage(createdMistakeId);
                                });
                                return;
                            }
                        }
                    }
                    runOnMain(() -> {
                        Toast.makeText(this, "添加成功", Toast.LENGTH_SHORT).show();
                        clearPendingCreateMistakeImage();
                        showMistakeDetailPage(createdMistakeId);
                    });
                } catch (ApiException | IOException | JSONException exception) {
                    runOnMain(() -> {
                        saveButton.setEnabled(true);
                        titleInput.setEnabled(true);
                        contentInput.setEnabled(true);
                        chapterInput.setEnabled(true);
                        knowledgePointInput.setEnabled(true);
                        errorTagsInput.setEnabled(true);
                        difficultyButton.setEnabled(true);
                        chooseImageButton.setEnabled(true);
                        cameraImageButton.setEnabled(true);
                        messageText.setTextColor(ERROR);
                        messageText.setText(readableMessage(exception));
                    });
                }
            });
        });

        setContentViewWithBottomNav(root, NavTab.NOTEBOOKS);
    }

    private void showMistakeDetailPage(int mistakeId) {
        showMistakeDetailPage(mistakeId, false, false);
    }

    private void showMistakeDetailPage(int mistakeId, boolean fromReviewRecommendations) {
        showMistakeDetailPage(mistakeId, fromReviewRecommendations, false);
    }

    private void showMistakeDetailFromProfile(int mistakeId) {
        showMistakeDetailPage(mistakeId, false, true);
    }

    private void showMistakeDetailPage(
            int mistakeId,
            boolean fromReviewRecommendations,
            boolean fromProfile
    ) {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = true;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        returnToReviewRecommendations = fromReviewRecommendations;
        returnToProfile = fromProfile;
        currentMistakeId = mistakeId;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(14));

        Button backButton = new Button(this);
        backButton.setText(fromProfile ? "返回我的" : (fromReviewRecommendations ? "返回推荐复习" : "返回错题列表"));
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> {
            if (returnToProfile) {
                showHomePage();
            } else if (returnToReviewRecommendations) {
                showReviewRecommendationsPage();
            } else if (currentNotebook != null) {
                showMistakeListPage(currentNotebook);
            } else {
                showNotebookListPage();
            }
        });
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = pageTitle("错题详情");
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        Button favoriteStarButton = new Button(this);
        favoriteStarButton.setText("☆");
        favoriteStarButton.setEnabled(false);
        favoriteStarButton.setContentDescription("重点状态加载中");
        styleSecondaryButton(favoriteStarButton);
        favoriteStarButton.setTextSize(22);
        titleRow.addView(favoriteStarButton, marginParams(dp(52), dp(46), dp(12), 0, 0, 0));
        root.addView(titleRow, marginParams(-1, -2, 0, 0, 0, dp(4)));

        TextView status = statusText("正在加载错题详情...");
        root.addView(status, marginParams(-1, -2, 0, dp(12), 0, dp(12)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout detailContainer = new LinearLayout(this);
        detailContainer.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(detailContainer, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        Button retryButton = new Button(this);
        retryButton.setText("重新加载");
        styleSecondaryButton(retryButton);
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));
        retryButton.setOnClickListener(view -> loadMistakeDetail(
                mistakeId,
                status,
                detailContainer,
                retryButton,
                favoriteStarButton
        ));

        setContentViewWithBottomNav(root, fromProfile ? NavTab.PROFILE : NavTab.NOTEBOOKS);
        loadMistakeDetail(mistakeId, status, detailContainer, retryButton, favoriteStarButton);
    }

    private void loadMistakeDetail(
            int mistakeId,
            TextView status,
            LinearLayout detailContainer,
            Button retryButton,
            Button favoriteStarButton
    ) {
        status.setText("正在加载错题详情...");
        status.setTextColor(TEXT_SECONDARY);
        retryButton.setVisibility(View.GONE);
        favoriteStarButton.setEnabled(false);
        favoriteStarButton.setText("☆");
        favoriteStarButton.setTextColor(GREEN_DARK);
        favoriteStarButton.setContentDescription("重点状态加载中");
        detailContainer.removeAllViews();

        executor.execute(() -> {
            try {
                MistakeDetail detail = apiClient.getMistakeDetail(mistakeId);
                runOnMain(() -> renderMistakeDetail(
                        detail,
                        status,
                        detailContainer,
                        retryButton,
                        favoriteStarButton
                ));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(ERROR);
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void renderMistakeDetail(
            MistakeDetail detail,
            TextView status,
            LinearLayout detailContainer,
            Button retryButton,
            Button favoriteStarButton
    ) {
        retryButton.setVisibility(View.GONE);
        detailContainer.removeAllViews();
        status.setText("加载完成");
        status.setTextColor(TEXT_SECONDARY);
        configureFavoriteStar(favoriteStarButton, detail, status);

        detailContainer.addView(sectionBlock("题目", detail.title.isEmpty() ? "未命名错题" : detail.title),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        detailContainer.addView(sectionBlock("内容/解析", detail.content.isEmpty() ? "暂无内容" : detail.content),
                marginParams(-1, -2, 0, 0, 0, dp(10)));

        List<MistakeImage> detailImages = validMistakeImages(detail.images);
        for (int index = 0; index < detailImages.size(); index++) {
            addMistakeImageBlock(
                    detailContainer,
                    detail.id,
                    detailImages.get(index),
                    index,
                    detailImages.size(),
                    status,
                    false
            );
        }

        detailContainer.addView(sectionBlock(
                        "分类",
                        classificationText(
                                detail.chapter,
                                detail.knowledgePoint,
                                detail.errorTags,
                                detail.difficultyLabel,
                                "\n"
                        )
                ),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        detailContainer.addView(sectionBlock("复习信息", detailMeta(detail)),
                marginParams(-1, -2, 0, 0, 0, dp(10)));
        detailContainer.addView(sectionBlock("创建时间", detail.createdAt.isEmpty() ? "暂无创建时间" : detail.createdAt),
                marginParams(-1, -2, 0, 0, 0, dp(14)));

        LinearLayout reviewBlock = titledActionBlock("复习操作", "根据这次复习结果更新掌握情况");

        Button rememberedButton = new Button(this);
        rememberedButton.setText("已掌握");
        stylePrimaryButton(rememberedButton);

        Button forgotButton = new Button(this);
        forgotButton.setText("仍然不会");
        styleWarningButton(forgotButton);

        rememberedButton.setOnClickListener(view -> submitReviewFeedback(
                detail.id,
                "remembered",
                status,
                rememberedButton,
                forgotButton
        ));
        forgotButton.setOnClickListener(view -> submitReviewFeedback(
                detail.id,
                "forgot",
                status,
                rememberedButton,
                forgotButton
        ));
        LinearLayout reviewActions = new LinearLayout(this);
        reviewActions.setOrientation(LinearLayout.HORIZONTAL);
        reviewActions.addView(rememberedButton, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams forgotParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        forgotParams.setMargins(dp(10), 0, 0, 0);
        reviewActions.addView(forgotButton, forgotParams);
        reviewBlock.addView(reviewActions, marginParams(-1, dp(48), 0, dp(10), 0, 0));
        detailContainer.addView(reviewBlock, marginParams(-1, -2, 0, 0, 0, dp(10)));

        Button aiAnalysisButton = new Button(this);
        aiAnalysisButton.setText("AI 分析");
        styleSecondaryButton(aiAnalysisButton);
        aiAnalysisButton.setOnClickListener(view -> loadAiAnalysis(detail.id, status, aiAnalysisButton));

        LinearLayout aiBlock = titledActionBlock("AI 辅助", "需要时查看错因分析和学习建议");
        aiBlock.addView(aiAnalysisButton, marginParams(-1, dp(48), 0, dp(10), 0, 0));
        detailContainer.addView(aiBlock, marginParams(-1, -2, 0, 0, 0, dp(10)));

        Button editButton = new Button(this);
        editButton.setText("编辑");
        stylePrimaryButton(editButton);
        editButton.setOnClickListener(view -> showEditMistakePage(detail));

        Button deleteButton = new Button(this);
        deleteButton.setText("删除");
        styleDangerButton(deleteButton);
        deleteButton.setOnClickListener(view -> confirmDeleteMistake(detail.id, status, deleteButton));

        LinearLayout bottomActions = new LinearLayout(this);
        bottomActions.setOrientation(LinearLayout.HORIZONTAL);
        bottomActions.addView(editButton, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        deleteParams.setMargins(dp(10), 0, 0, 0);
        bottomActions.addView(deleteButton, deleteParams);

        LinearLayout manageBlock = titledActionBlock("更多操作", "编辑内容或删除这道错题");
        manageBlock.addView(bottomActions, marginParams(-1, dp(48), 0, dp(10), 0, 0));
        detailContainer.addView(manageBlock, marginParams(-1, -2, 0, 0, 0, dp(16)));
    }

    private void configureFavoriteStar(Button favoriteStarButton, MistakeDetail detail, TextView status) {
        favoriteStarButton.setEnabled(true);
        favoriteStarButton.setText(detail.isFavorite ? "★" : "☆");
        favoriteStarButton.setContentDescription(detail.isFavorite ? "取消重点题" : "设为重点题");
        styleButton(
                favoriteStarButton,
                detail.isFavorite ? GREEN_SOFT : CARD_BACKGROUND,
                detail.isFavorite ? WARM_ACCENT : GREEN_DARK,
                detail.isFavorite ? WARM_ACCENT : GREEN_BORDER
        );
        favoriteStarButton.setTextSize(24);
        favoriteStarButton.setOnClickListener(view -> submitFavoriteToggle(
                detail.id,
                !detail.isFavorite,
                status,
                favoriteStarButton
        ));
    }

    private LinearLayout titledActionBlock(String label, String hint) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyCardStyle(block);

        TextView labelView = text(label, 14, GREEN_DARK);
        labelView.setTypeface(null, android.graphics.Typeface.BOLD);
        block.addView(labelView, matchWrap());

        if (!hint.isEmpty()) {
            TextView hintView = text(hint, 14, TEXT_SECONDARY);
            block.addView(hintView, marginParams(-1, -2, 0, dp(6), 0, 0));
        }
        return block;
    }

    private void addMistakeImageBlock(
            LinearLayout container,
            int mistakeId,
            MistakeImage image,
            int index,
            int totalCount,
            TextView status,
            boolean allowDelete
    ) {
        if (image == null || !hasUsableImageReference(image.imageUrl)) {
            return;
        }
        LinearLayout imageBlock = new LinearLayout(this);
        imageBlock.setOrientation(LinearLayout.VERTICAL);
        imageBlock.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyCardStyle(imageBlock);

        TextView imageTitle = text("图片 " + (index + 1) + " / " + totalCount, 14, GREEN_DARK);
        imageTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        imageBlock.addView(imageTitle, matchWrap());

        TextView imageStatus = text("正在加载图片...", 14, TEXT_SECONDARY);
        imageBlock.addView(imageStatus, marginParams(-1, -2, 0, dp(8), 0, dp(8)));

        ImageView imageView = new ImageView(this);
        imageView.setAdjustViewBounds(true);
        imageView.setMaxHeight(dp(320));
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setVisibility(View.GONE);
        imageBlock.addView(imageView, marginParams(
                -1,
                -2,
                0,
                0,
                0,
                allowDelete && image.id > 0 ? dp(10) : 0
        ));

        if (allowDelete && image.id > 0) {
            Button deleteImageButton = new Button(this);
            deleteImageButton.setText("删除这张图片");
            styleDangerButton(deleteImageButton);
            deleteImageButton.setOnClickListener(view -> confirmDeleteMistakeImage(
                    mistakeId,
                    image.id,
                    status,
                    deleteImageButton
            ));
            imageBlock.addView(deleteImageButton, marginParams(-1, dp(44), 0, 0, 0, 0));
        }

        container.addView(imageBlock, marginParams(-1, -2, 0, 0, 0, dp(10)));
        loadDetailImage(image.imageUrl, imageView, imageStatus);
    }

    private void loadAiAnalysis(int mistakeId, TextView status, Button aiAnalysisButton) {
        String originalText = aiAnalysisButton.getText().toString();
        aiAnalysisButton.setEnabled(false);
        aiAnalysisButton.setText("分析中...");
        status.setTextColor(TEXT_SECONDARY);
        status.setText("分析中");

        executor.execute(() -> {
            try {
                AiAnalysis analysis = apiClient.getAiAnalysis(mistakeId);
                runOnMain(() -> {
                    aiAnalysisButton.setEnabled(true);
                    aiAnalysisButton.setText(originalText);
                    status.setTextColor(TEXT_SECONDARY);
                    status.setText("分析完成");
                    showAiAnalysisDialog(analysis);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    aiAnalysisButton.setEnabled(true);
                    aiAnalysisButton.setText(originalText);
                    status.setTextColor(ERROR);
                    status.setText(readableMessage(exception));
                });
            }
        });
    }

    private void showAiAnalysisDialog(AiAnalysis analysis) {
        String message = "错因分析\n"
                + safeText(analysis.analysis, "暂无分析内容")
                + "\n\n可能原因\n"
                + bulletList(analysis.possibleReasons)
                + "\n\n学习建议\n"
                + bulletList(analysis.studySuggestions)
                + "\n\n复习优先级：" + reviewPriorityLabel(analysis.reviewPriority);

        new AlertDialog.Builder(this)
                .setTitle("AI 错因分析")
                .setMessage(message)
                .setPositiveButton("知道了", null)
                .show();
    }

    private String bulletList(List<String> items) {
        if (items == null || items.isEmpty()) {
            return "暂无";
        }

        StringBuilder builder = new StringBuilder();
        for (String item : items) {
            if (item == null || item.trim().isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append("\n");
            }
            builder.append("• ").append(item.trim());
        }
        return builder.length() == 0 ? "暂无" : builder.toString();
    }

    private String safeText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    private String reviewPriorityLabel(String priority) {
        String normalized = priority == null ? "" : priority.trim().toLowerCase(Locale.ROOT);
        if ("high".equals(normalized)) {
            return "高";
        }
        if ("medium".equals(normalized)) {
            return "中";
        }
        if ("low".equals(normalized)) {
            return "低";
        }
        return priority == null || priority.trim().isEmpty() ? "暂无" : priority.trim();
    }

    private static boolean hasUsableImageReference(String value) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        String normalized = trimmed.toLowerCase(Locale.ROOT);
        return !"null".equals(normalized)
                && !"[]".equals(normalized)
                && !"{}".equals(normalized);
    }

    private static String normalizeImageReference(String imageUrl, String imagePath) {
        if (hasUsableImageReference(imageUrl)) {
            return imageUrl.trim();
        }
        if (!hasUsableImageReference(imagePath)) {
            return "";
        }
        String trimmedPath = imagePath.trim();
        String lowerPath = trimmedPath.toLowerCase(Locale.ROOT);
        if (trimmedPath.startsWith("/") || lowerPath.startsWith("http")) {
            return trimmedPath;
        }
        return "/static/" + trimmedPath;
    }

    private List<MistakeImage> validMistakeImages(List<MistakeImage> images) {
        List<MistakeImage> validImages = new ArrayList<>();
        if (images == null) {
            return validImages;
        }
        for (MistakeImage image : images) {
            if (image != null && hasUsableImageReference(image.imageUrl)) {
                validImages.add(image);
            }
        }
        return validImages;
    }

    @SuppressWarnings("deprecation")
    private void openImagePicker(int mistakeId, TextView status, Button uploadButton) {
        pendingImageUploadMistakeId = mistakeId;
        pendingImageUploadStatus = status;
        pendingImageUploadButton = uploadButton;
        pendingImageUploadButtonText = "上传图片";

        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

        try {
            startActivityForResult(Intent.createChooser(intent, "选择图片"), REQUEST_PICK_IMAGE);
        } catch (Exception exception) {
            pendingImageUploadMistakeId = -1;
            clearPendingImageUploadViews();
            status.setTextColor(ERROR);
            status.setText("无法打开图片选择器");
        }
    }

    private void openCameraForUpload(int mistakeId, TextView status, Button cameraButton) {
        pendingImageUploadMistakeId = mistakeId;
        pendingImageUploadStatus = status;
        pendingImageUploadButton = cameraButton;
        pendingImageUploadButtonText = "拍照上传";

        try {
            pendingCameraImageFile = createCameraImageFile();
            pendingCameraImageUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    pendingCameraImageFile
            );
            takePictureLauncher.launch(pendingCameraImageUri);
        } catch (Exception exception) {
            pendingImageUploadMistakeId = -1;
            pendingCameraImageUri = null;
            deletePendingCameraFile();
            clearPendingImageUploadViews();
            status.setTextColor(ERROR);
            status.setText("无法打开相机");
        }
    }

    private void handleCameraResult(Boolean success) {
        int mistakeId = pendingImageUploadMistakeId;
        Uri imageUri = pendingCameraImageUri;
        File imageFile = pendingCameraImageFile;
        pendingImageUploadMistakeId = -1;
        pendingCameraImageUri = null;
        pendingCameraImageFile = null;

        if (!Boolean.TRUE.equals(success)) {
            if (imageFile != null && imageFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                imageFile.delete();
            }
            clearPendingImageUploadViews();
            return;
        }

        if (mistakeId <= 0 || imageUri == null) {
            if (imageFile != null && imageFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                imageFile.delete();
            }
            clearPendingImageUploadViews();
            Toast.makeText(this, "无法识别当前错题", Toast.LENGTH_SHORT).show();
            return;
        }

        List<CreateImageEditRequest> editRequests = new ArrayList<>();
        editRequests.add(new CreateImageEditRequest(imageUri, "拍照图片", imageFile));
        startUploadImageEditQueue(
                mistakeId,
                editRequests,
                pendingImageUploadStatus,
                pendingImageUploadButton
        );
    }

    private File createCameraImageFile() throws IOException {
        File directory = new File(getCacheDir(), "camera_images");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("无法创建图片缓存");
        }
        return File.createTempFile("mistake_" + System.currentTimeMillis() + "_", ".jpg", directory);
    }

    private void deletePendingCameraFile() {
        if (pendingCameraImageFile != null && pendingCameraImageFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            pendingCameraImageFile.delete();
        }
        pendingCameraImageFile = null;
    }

    private void uploadSelectedImage(int mistakeId, Uri imageUri) {
        List<Uri> imageUris = new ArrayList<>();
        imageUris.add(imageUri);
        uploadSelectedImages(mistakeId, imageUris);
    }

    private void uploadSelectedImages(int mistakeId, List<Uri> imageUris) {
        TextView status = pendingImageUploadStatus;
        Button uploadButton = pendingImageUploadButton;
        if (status != null) {
            status.setTextColor(TEXT_SECONDARY);
            status.setText(imageUris.size() > 1 ? "上传 " + imageUris.size() + " 张图片中..." : "上传中...");
        }
        if (uploadButton != null) {
            uploadButton.setEnabled(false);
            uploadButton.setText("上传中...");
        }

        executor.execute(() -> {
            try {
                for (Uri imageUri : imageUris) {
                    apiClient.uploadMistakeImage(mistakeId, imageUri);
                }
                runOnMain(() -> {
                    Toast.makeText(this, imageUris.size() > 1 ? "图片已上传" : "上传成功", Toast.LENGTH_SHORT).show();
                    deletePendingCameraFile();
                    clearPendingImageUploadViews();
                    showMistakeDetailPage(mistakeId, returnToReviewRecommendations, returnToProfile);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    deletePendingCameraFile();
                    if (uploadButton != null) {
                        uploadButton.setEnabled(true);
                        uploadButton.setText(pendingImageUploadButtonText);
                    }
                    if (status != null) {
                        status.setTextColor(ERROR);
                        status.setText(readableMessage(exception));
                    } else {
                        Toast.makeText(this, readableMessage(exception), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void uploadEditedImages(
            int mistakeId,
            List<EditedImageUpload> images,
            TextView status,
            Button uploadButton
    ) {
        if (status != null) {
            status.setTextColor(TEXT_SECONDARY);
            status.setText(images.size() > 1 ? "上传 " + images.size() + " 张图片中..." : "上传中...");
        }
        if (uploadButton != null) {
            uploadButton.setEnabled(false);
            uploadButton.setText("上传中...");
        }

        executor.execute(() -> {
            try {
                for (EditedImageUpload image : images) {
                    apiClient.uploadMistakeImage(mistakeId, image.uri);
                }
                runOnMain(() -> {
                    for (EditedImageUpload image : images) {
                        image.deleteTemporaryFiles();
                    }
                    Toast.makeText(this, images.size() > 1 ? "图片已上传" : "上传成功", Toast.LENGTH_SHORT).show();
                    clearPendingImageUploadViews();
                    showMistakeDetailPage(mistakeId, returnToReviewRecommendations, returnToProfile);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    for (EditedImageUpload image : images) {
                        image.deleteTemporaryFiles();
                    }
                    if (uploadButton != null) {
                        uploadButton.setEnabled(true);
                        uploadButton.setText(pendingImageUploadButtonText);
                    }
                    if (status != null) {
                        status.setTextColor(ERROR);
                        status.setText(readableMessage(exception));
                    } else {
                        Toast.makeText(this, readableMessage(exception), Toast.LENGTH_SHORT).show();
                    }
                    clearPendingImageUploadViews();
                });
            }
        });
    }

    private void clearPendingImageUploadViews() {
        pendingImageUploadStatus = null;
        pendingImageUploadButton = null;
        pendingImageUploadButtonText = "上传图片";
    }

    @SuppressWarnings("deprecation")
    private void openCreateImagePicker(TextView status, Button chooseButton) {
        if (pendingCreateMistakeImages.size() >= MAX_CREATE_IMAGES) {
            status.setTextColor(ERROR);
            status.setText("最多添加 " + MAX_CREATE_IMAGES + " 张图片");
            return;
        }

        pendingCreateImageStatus = status;
        pendingCreateImageButton = chooseButton;
        if (chooseButton != null) {
            chooseButton.setEnabled(false);
            chooseButton.setText("选择中...");
        }
        if (status != null) {
            status.setTextColor(TEXT_SECONDARY);
            status.setText("正在打开图片选择器...");
        }

        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

        try {
            startActivityForResult(Intent.createChooser(intent, "选择图片"), REQUEST_PICK_CREATE_IMAGE);
        } catch (Exception exception) {
            restoreCreateImagePicker();
            if (status != null) {
                status.setTextColor(ERROR);
                status.setText("无法打开图片选择器");
            }
            clearPendingCreateImageViews();
        }
    }

    private void handleCreateImagePickResult(int resultCode, Intent data) {
        TextView status = pendingCreateImageStatus;
        restoreCreateImagePicker();

        if (resultCode != RESULT_OK || data == null) {
            if (status != null) {
                updateCreateImageStatus(status);
            }
            clearPendingCreateImageViews();
            return;
        }

        List<CreateImageEditRequest> editRequests = new ArrayList<>();
        int remainingSlots = MAX_CREATE_IMAGES - pendingCreateMistakeImages.size();
        ClipData clipData = data.getClipData();
        if (clipData != null) {
            for (int index = 0; index < clipData.getItemCount(); index++) {
                if (editRequests.size() >= remainingSlots) {
                    break;
                }
                editRequests.add(new CreateImageEditRequest(clipData.getItemAt(index).getUri(), "相册图片", null));
            }
        } else if (data.getData() != null) {
            if (remainingSlots > 0) {
                editRequests.add(new CreateImageEditRequest(data.getData(), "相册图片", null));
            }
        }

        if (status != null) {
            if (!editRequests.isEmpty()) {
                status.setTextColor(GREEN_DARK);
                status.setText("请选择裁切范围，完成后加入预览");
            } else {
                status.setTextColor(ERROR);
                status.setText("没有可添加的图片，最多 " + MAX_CREATE_IMAGES + " 张");
            }
        }
        clearPendingCreateImageViews();
        startCreateImageEditQueue(editRequests, status);
    }

    private void restoreCreateImagePicker() {
        if (pendingCreateImageButton != null) {
            pendingCreateImageButton.setEnabled(true);
            pendingCreateImageButton.setText("相册多选");
        }
    }

    private void clearPendingCreateImageViews() {
        pendingCreateImageStatus = null;
        pendingCreateImageButton = null;
    }

    private void clearPendingCreateMistakeImage() {
        clearPendingCreateImageEditQueue();
        pendingCreateMistakeImageUri = null;
        for (PendingMistakeImage image : pendingCreateMistakeImages) {
            image.deleteTemporaryFiles();
        }
        pendingCreateMistakeImages.clear();
        pendingCreateImagePreviewList = null;
        pendingCreateTitleInput = null;
        pendingCreateContentInput = null;
        pendingCreateCameraImageUri = null;
        pendingCreateCameraImageFile = null;
        clearPendingCreateImageViews();
    }

    private void clearPendingCreateImageEditQueue() {
        // Image editing is modal; each pending source is cleaned when its dialog is canceled or completed.
    }

    private void openCreateCamera(TextView status, Button cameraButton) {
        if (pendingCreateMistakeImages.size() >= MAX_CREATE_IMAGES) {
            status.setTextColor(ERROR);
            status.setText("最多添加 " + MAX_CREATE_IMAGES + " 张图片");
            return;
        }

        pendingCreateImageStatus = status;
        pendingCreateImageButton = cameraButton;
        cameraButton.setEnabled(false);
        cameraButton.setText("拍照中...");
        status.setTextColor(TEXT_SECONDARY);
        status.setText("正在打开相机...");

        try {
            pendingCreateCameraImageFile = createCameraImageFile();
            pendingCreateCameraImageUri = FileProvider.getUriForFile(
                    this,
                    getPackageName() + ".fileprovider",
                    pendingCreateCameraImageFile
            );
            takeCreatePictureLauncher.launch(pendingCreateCameraImageUri);
        } catch (Exception exception) {
            if (pendingCreateCameraImageFile != null && pendingCreateCameraImageFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                pendingCreateCameraImageFile.delete();
            }
            pendingCreateCameraImageFile = null;
            pendingCreateCameraImageUri = null;
            restoreCreateCameraButton();
            clearPendingCreateImageViews();
            status.setTextColor(ERROR);
            status.setText("无法打开相机");
        }
    }

    private void handleCreateCameraResult(Boolean success) {
        TextView status = pendingCreateImageStatus;
        Uri imageUri = pendingCreateCameraImageUri;
        File imageFile = pendingCreateCameraImageFile;
        pendingCreateCameraImageUri = null;
        pendingCreateCameraImageFile = null;
        restoreCreateCameraButton();

        if (!Boolean.TRUE.equals(success) || imageUri == null) {
            if (imageFile != null && imageFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                imageFile.delete();
            }
            if (status != null) {
                updateCreateImageStatus(status);
            }
            clearPendingCreateImageViews();
            return;
        }

        if (status != null) {
            status.setTextColor(GREEN_DARK);
            status.setText("请选择裁切范围，完成后加入预览");
        }
        clearPendingCreateImageViews();
        List<CreateImageEditRequest> editRequests = new ArrayList<>();
        editRequests.add(new CreateImageEditRequest(imageUri, "拍照图片", imageFile));
        startCreateImageEditQueue(editRequests, status);
    }

    private void restoreCreateCameraButton() {
        if (pendingCreateImageButton != null) {
            pendingCreateImageButton.setEnabled(true);
            pendingCreateImageButton.setText("拍照添加");
        }
    }

    private boolean addPendingCreateImage(Uri uri, String sourceLabel) {
        return addPendingCreateImage(uri, sourceLabel, null);
    }

    private boolean addPendingCreateImage(Uri uri, String sourceLabel, File sourceFile) {
        return addPendingCreateImage(uri, sourceLabel, sourceFile, null);
    }

    private boolean addPendingCreateImage(Uri uri, String sourceLabel, File sourceFile, File generatedFile) {
        if (uri == null || pendingCreateMistakeImages.size() >= MAX_CREATE_IMAGES) {
            if (generatedFile != null && generatedFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                generatedFile.delete();
            }
            if (sourceFile != null && sourceFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                sourceFile.delete();
            }
            return false;
        }
        PendingMistakeImage image = new PendingMistakeImage(uri, sourceLabel, sourceFile);
        if (generatedFile != null) {
            image.generatedFiles.add(generatedFile);
        }
        pendingCreateMistakeImages.add(image);
        return true;
    }

    private void startCreateImageEditQueue(List<CreateImageEditRequest> editRequests, TextView status) {
        if (editRequests == null || editRequests.isEmpty()) {
            renderCreateImagePreviews(status);
            return;
        }
        final int[] addedCount = {0};
        startImageEditQueue(
                editRequests,
                status,
                new ImageEditResultCallback() {
                    @Override
                    public void onImageEditCompleted(
                            CreateImageEditRequest request,
                            Uri finalUri,
                            File generatedFile,
                            boolean edited
                    ) {
                        String label = edited ? request.sourceLabel + "（已编辑）" : request.sourceLabel;
                        if (addPendingCreateImage(finalUri, label, request.sourceFile, generatedFile)) {
                            addedCount[0]++;
                        }
                    }

                    @Override
                    public void onImageEditCanceled(CreateImageEditRequest request) {
                        request.deleteSourceFile();
                    }
                },
                () -> {
                    renderCreateImagePreviews(status);
                    if (status != null && addedCount[0] > 0) {
                        status.setTextColor(GREEN_DARK);
                        status.setText("已确认 " + addedCount[0] + " 张图片，保存时会压缩上传");
                    }
                }
        );
    }

    private void startUploadImageEditQueue(
            int mistakeId,
            List<CreateImageEditRequest> editRequests,
            TextView status,
            Button uploadButton
    ) {
        if (editRequests == null || editRequests.isEmpty()) {
            clearPendingImageUploadViews();
            return;
        }

        List<EditedImageUpload> editedUploads = new ArrayList<>();
        if (status != null) {
            status.setTextColor(TEXT_SECONDARY);
            status.setText("请选择裁切范围，完成后上传");
        }

        startImageEditQueue(
                editRequests,
                status,
                new ImageEditResultCallback() {
                    @Override
                    public void onImageEditCompleted(
                            CreateImageEditRequest request,
                            Uri finalUri,
                            File generatedFile,
                            boolean edited
                    ) {
                        editedUploads.add(new EditedImageUpload(finalUri, request.sourceFile, generatedFile));
                    }

                    @Override
                    public void onImageEditCanceled(CreateImageEditRequest request) {
                        request.deleteSourceFile();
                    }
                },
                () -> {
                    if (editedUploads.isEmpty()) {
                        if (uploadButton != null) {
                            uploadButton.setEnabled(true);
                            uploadButton.setText(pendingImageUploadButtonText);
                        }
                        if (status != null) {
                            status.setTextColor(TEXT_SECONDARY);
                            status.setText("已取消图片上传");
                        }
                        clearPendingImageUploadViews();
                        return;
                    }
                    uploadEditedImages(mistakeId, editedUploads, status, uploadButton);
                }
        );
    }

    private void startImageEditQueue(
            List<CreateImageEditRequest> editRequests,
            TextView status,
            ImageEditResultCallback callback,
            Runnable onComplete
    ) {
        showNextImageEditor(editRequests, 0, status, callback, onComplete);
    }

    private void showNextImageEditor(
            List<CreateImageEditRequest> editRequests,
            int index,
            TextView status,
            ImageEditResultCallback callback,
        Runnable onComplete
    ) {
        if (index >= editRequests.size()) {
            onComplete.run();
            return;
        }

        CreateImageEditRequest request = editRequests.get(index);
        int displayIndex = index + 1;
        int total = editRequests.size();
        if (status != null) {
            status.setTextColor(TEXT_SECONDARY);
            status.setText("正在编辑第 " + displayIndex + " / " + total + " 张图片");
        }
        showCreateImageEditor(
                request,
                displayIndex,
                total,
                callback,
                () -> showNextImageEditor(editRequests, index + 1, status, callback, onComplete)
        );
    }

    private void showCreateImageEditor(
            CreateImageEditRequest request,
            int displayIndex,
            int total,
            ImageEditResultCallback callback,
            Runnable finishAction
    ) {
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCanceledOnTouchOutside(false);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(18), dp(16), dp(16));
        root.setBackgroundColor(SURFACE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        Button cancelButton = new Button(this);
        cancelButton.setText("取消");
        styleSecondaryButton(cancelButton);
        header.addView(cancelButton, new LinearLayout.LayoutParams(dp(82), dp(44)));

        TextView title = text("编辑图片 " + displayIndex + " / " + total, 18, TEXT_PRIMARY);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));

        Button doneButton = new Button(this);
        doneButton.setText("完成");
        doneButton.setEnabled(false);
        stylePrimaryButton(doneButton);
        header.addView(doneButton, new LinearLayout.LayoutParams(dp(82), dp(44)));
        root.addView(header, marginParams(-1, dp(44), 0, 0, 0, dp(10)));

        TextView hint = text("拖动边框自由裁切；不调整直接完成会使用原图", 14, TEXT_SECONDARY);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint, marginParams(-1, -2, 0, 0, 0, dp(10)));

        ProgressBar progressBar = new ProgressBar(this);
        root.addView(progressBar, marginParams(-1, dp(48), 0, dp(20), 0, dp(8)));

        CreateImageEditorView editorView = new CreateImageEditorView(this);
        editorView.setVisibility(View.GONE);
        root.addView(editorView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        Button rotateButton = new Button(this);
        rotateButton.setText("旋转 90°");
        rotateButton.setEnabled(false);
        styleSecondaryButton(rotateButton);
        root.addView(rotateButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        final boolean[] handled = {false};
        cancelButton.setOnClickListener(view -> {
            handled[0] = true;
            callback.onImageEditCanceled(request);
            editorView.releaseBitmap();
            dialog.dismiss();
            finishAction.run();
        });
        dialog.setOnCancelListener(dialogInterface -> {
            if (!handled[0]) {
                handled[0] = true;
                callback.onImageEditCanceled(request);
                editorView.releaseBitmap();
                finishAction.run();
            }
        });
        rotateButton.setOnClickListener(view -> editorView.rotateClockwise());
        doneButton.setOnClickListener(view -> {
            handled[0] = true;
            doneButton.setEnabled(false);
            cancelButton.setEnabled(false);
            rotateButton.setEnabled(false);
            if (!editorView.hasEdits()) {
                callback.onImageEditCompleted(request, request.uri, null, false);
                editorView.releaseBitmap();
                dialog.dismiss();
                finishAction.run();
                return;
            }

            Bitmap editedBitmap;
            try {
                editedBitmap = editorView.createEditedBitmap();
            } catch (IllegalStateException exception) {
                Toast.makeText(this, "无法生成编辑后的图片", Toast.LENGTH_SHORT).show();
                callback.onImageEditCanceled(request);
                editorView.releaseBitmap();
                dialog.dismiss();
                finishAction.run();
                return;
            }
            executor.execute(() -> {
                try {
                    File editedFile = createEditedImageFile(editedBitmap);
                    runOnMain(() -> {
                        Uri editedUri = Uri.fromFile(editedFile);
                        callback.onImageEditCompleted(request, editedUri, editedFile, true);
                        editorView.releaseBitmap();
                        dialog.dismiss();
                        finishAction.run();
                    });
                } catch (IOException exception) {
                    runOnMain(() -> {
                        callback.onImageEditCanceled(request);
                        Toast.makeText(this, "图片编辑失败：" + readableMessage(exception), Toast.LENGTH_SHORT).show();
                        editorView.releaseBitmap();
                        dialog.dismiss();
                        finishAction.run();
                    });
                } finally {
                    editedBitmap.recycle();
                }
            });
        });

        dialog.setContentView(root);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        executor.execute(() -> {
            try {
                Bitmap bitmap = decodeScaledBitmap(request.uri, 2400);
                runOnMain(() -> {
                    if (handled[0] || !dialog.isShowing()) {
                        bitmap.recycle();
                        return;
                    }
                    progressBar.setVisibility(View.GONE);
                    editorView.setBitmap(bitmap);
                    editorView.setVisibility(View.VISIBLE);
                    rotateButton.setEnabled(true);
                    doneButton.setEnabled(true);
                });
            } catch (IOException exception) {
                runOnMain(() -> {
                    if (handled[0] || !dialog.isShowing()) {
                        return;
                    }
                    handled[0] = true;
                    callback.onImageEditCanceled(request);
                    Toast.makeText(this, "图片读取失败：" + readableMessage(exception), Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                    finishAction.run();
                });
            }
        });
    }

    private void renderCreateImagePreviews(TextView status) {
        updateCreateImageStatus(status);
        if (pendingCreateImagePreviewList == null) {
            return;
        }

        pendingCreateImagePreviewList.removeAllViews();
        for (int index = 0; index < pendingCreateMistakeImages.size(); index++) {
            PendingMistakeImage image = pendingCreateMistakeImages.get(index);
            pendingCreateImagePreviewList.addView(
                    createPendingImagePreview(image, index, status),
                    marginParams(-1, -2, 0, 0, 0, dp(10))
            );
        }
    }

    private View createPendingImagePreview(PendingMistakeImage image, int index, TextView status) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        applyCardStyle(card);

        TextView title = text(
                "图片 " + (index + 1) + " · " + image.sourceLabel,
                14,
                GREEN_DARK
        );
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        card.addView(title, matchWrap());

        ImageView preview = new ImageView(this);
        preview.setImageURI(image.uri);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setAdjustViewBounds(true);
        card.addView(preview, marginParams(-1, dp(150), 0, dp(8), 0, dp(10)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        Button deleteButton = new Button(this);
        deleteButton.setText("删除");
        styleDangerButton(deleteButton);
        deleteButton.setOnClickListener(view -> {
            pendingCreateMistakeImages.remove(image);
            image.deleteTemporaryFiles();
            renderCreateImagePreviews(status);
        });
        actions.addView(deleteButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(44)
        ));

        card.addView(actions, marginParams(-1, dp(44), 0, 0, 0, 0));
        return card;
    }

    private void updateCreateImageStatus(TextView status) {
        if (status == null) {
            return;
        }
        int count = pendingCreateMistakeImages.size();
        status.setTextColor(count > 0 ? GREEN_DARK : TEXT_SECONDARY);
        status.setText(count > 0
                ? "已添加 " + count + " 张图片，保存时会压缩上传"
                : "未添加图片");
    }

    private File createEditedImageFile(Bitmap bitmap) throws IOException {
        File directory = new File(getCacheDir(), "create_image_edits");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("无法创建图片缓存");
        }

        File outputFile = File.createTempFile("mistake_create_edit_", ".jpg", directory);
        try (FileOutputStream outputStream = new FileOutputStream(outputFile)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 92, outputStream)) {
                throw new IOException("图片编辑失败");
            }
        }
        return outputFile;
    }

    private Uri prepareImageForUpload(PendingMistakeImage image) throws IOException {
        Bitmap source = decodeScaledBitmap(image.uri, 1800);

        File directory = new File(getCacheDir(), "upload_images");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("无法创建图片缓存");
        }

        File outputFile = File.createTempFile("mistake_upload_", ".jpg", directory);
        try (FileOutputStream outputStream = new FileOutputStream(outputFile)) {
            if (!source.compress(Bitmap.CompressFormat.JPEG, 82, outputStream)) {
                throw new IOException("图片压缩失败");
            }
        } finally {
            source.recycle();
        }

        image.generatedFiles.add(outputFile);
        return Uri.fromFile(outputFile);
    }

    private Bitmap decodeScaledBitmap(Uri uri, int maxSize) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream inputStream = getContentResolver().openInputStream(uri)) {
            if (inputStream == null) {
                throw new IOException("无法读取图片");
            }
            BitmapFactory.decodeStream(inputStream, null, bounds);
        }

        int sampleSize = 1;
        while (
                bounds.outWidth / sampleSize > maxSize
                        || bounds.outHeight / sampleSize > maxSize
        ) {
            sampleSize *= 2;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        try (InputStream inputStream = getContentResolver().openInputStream(uri)) {
            if (inputStream == null) {
                throw new IOException("无法读取图片");
            }
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream, null, options);
            if (bitmap == null) {
                throw new IOException("无法解析图片");
            }
            return bitmap;
        }
    }

    private Bitmap rotateBitmap(Bitmap bitmap, int degrees) {
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
    }

    private void submitReviewFeedback(
            int mistakeId,
            String result,
            TextView status,
            Button rememberedButton,
            Button forgotButton
    ) {
        rememberedButton.setEnabled(false);
        forgotButton.setEnabled(false);
        String originalRememberedText = rememberedButton.getText().toString();
        String originalForgotText = forgotButton.getText().toString();
        if ("remembered".equals(result)) {
            rememberedButton.setText("提交中...");
        } else {
            forgotButton.setText("提交中...");
        }
        status.setTextColor(TEXT_SECONDARY);
        status.setText("提交中...");

        executor.execute(() -> {
            try {
                apiClient.recordReviewFeedback(mistakeId, result);
                runOnMain(() -> {
                    Toast.makeText(this, "复习记录已更新", Toast.LENGTH_SHORT).show();
                    showMistakeDetailPage(mistakeId, returnToReviewRecommendations, returnToProfile);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    rememberedButton.setEnabled(true);
                    forgotButton.setEnabled(true);
                    rememberedButton.setText(originalRememberedText);
                    forgotButton.setText(originalForgotText);
                    status.setTextColor(ERROR);
                    status.setText(readableMessage(exception));
                });
            }
        });
    }

    private void submitFavoriteToggle(
            int mistakeId,
            boolean favorite,
            TextView status,
            Button favoriteButton
    ) {
        String originalText = favoriteButton.getText().toString();
        favoriteButton.setEnabled(false);
        favoriteButton.setText("★".equals(originalText) || "☆".equals(originalText) ? "..." : "保存中...");
        status.setTextColor(TEXT_SECONDARY);
        status.setText("正在更新重点题...");

        executor.execute(() -> {
            try {
                apiClient.setMistakeFavorite(mistakeId, favorite);
                runOnMain(() -> {
                    Toast.makeText(this, favorite ? "已设为重点题" : "已取消重点题", Toast.LENGTH_SHORT).show();
                    showMistakeDetailPage(mistakeId, returnToReviewRecommendations, returnToProfile);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    favoriteButton.setEnabled(true);
                    favoriteButton.setText(originalText);
                    status.setTextColor(ERROR);
                    status.setText(readableMessage(exception));
                });
            }
        });
    }

    private void confirmDeleteMistake(int mistakeId, TextView status, Button deleteButton) {
        new AlertDialog.Builder(this)
                .setMessage("确定要删除这道错题吗？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> deleteMistake(mistakeId, status, deleteButton))
                .show();
    }

    private void deleteMistake(int mistakeId, TextView status, Button deleteButton) {
        deleteButton.setEnabled(false);
        deleteButton.setText("删除中...");
        status.setTextColor(TEXT_SECONDARY);
        status.setText("删除中...");

        executor.execute(() -> {
            try {
                apiClient.deleteMistake(mistakeId);
                runOnMain(() -> {
                    Toast.makeText(this, "删除成功", Toast.LENGTH_SHORT).show();
                    if (returnToProfile) {
                        showHomePage();
                    } else if (currentNotebook != null) {
                        showMistakeListPage(currentNotebook);
                    } else if (returnToReviewRecommendations) {
                        showReviewRecommendationsPage();
                    } else {
                        showNotebookListPage();
                    }
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    deleteButton.setEnabled(true);
                    deleteButton.setText("删除");
                    status.setTextColor(ERROR);
                    status.setText(readableMessage(exception));
                });
            }
        });
    }

    private void confirmDeleteMistakeImage(
            int mistakeId,
            int imageId,
            TextView status,
            Button deleteButton
    ) {
        new AlertDialog.Builder(this)
                .setMessage("确定要删除这张图片吗？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> deleteMistakeImage(
                        mistakeId,
                        imageId,
                        status,
                        deleteButton
                ))
                .show();
    }

    private void deleteMistakeImage(
            int mistakeId,
            int imageId,
            TextView status,
            Button deleteButton
    ) {
        deleteButton.setEnabled(false);
        deleteButton.setText("删除中...");
        status.setTextColor(TEXT_SECONDARY);
        status.setText("删除图片中...");

        executor.execute(() -> {
            try {
                apiClient.deleteMistakeImage(imageId);
                runOnMain(() -> {
                    Toast.makeText(this, "图片已删除", Toast.LENGTH_SHORT).show();
                    showMistakeDetailPage(mistakeId, returnToReviewRecommendations, returnToProfile);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    deleteButton.setEnabled(true);
                    deleteButton.setText("删除这张图片");
                    status.setTextColor(ERROR);
                    status.setText(readableMessage(exception));
                });
            }
        });
    }

    private void showEditMistakePage(MistakeDetail detail) {
        showingHome = false;
        showingNotebookList = false;
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = true;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingStatsOverview = false;
        showingRegister = false;
        currentMistakeId = detail.id;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText("返回错题详情");
        styleSecondaryButton(backButton);
        backButton.setOnClickListener(view -> showMistakeDetailPage(detail.id, returnToReviewRecommendations, returnToProfile));
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = pageTitle("编辑错题");
        root.addView(title, matchWrap());

        TextView status = text("", 14, ERROR);
        root.addView(status, marginParams(-1, -2, 0, dp(8), 0, dp(12)));

        ScrollView scrollView = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        scrollView.addView(form, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT
        ));
        root.addView(scrollView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        EditText titleInput = input("题目", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        titleInput.setMinLines(2);
        titleInput.setGravity(Gravity.TOP | Gravity.START);
        titleInput.setText(detail.title);
        form.addView(titleInput, marginParams(-1, dp(96), 0, 0, 0, dp(12)));

        EditText contentInput = input("解析/答案", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        contentInput.setMinLines(5);
        contentInput.setGravity(Gravity.TOP | Gravity.START);
        contentInput.setText(detail.content);
        form.addView(contentInput, marginParams(-1, dp(160), 0, 0, 0, dp(12)));

        EditText chapterInput = input("章节（如：函数与导数）", InputType.TYPE_CLASS_TEXT);
        chapterInput.setText(detail.chapter);
        form.addView(chapterInput, marginParams(-1, dp(52), 0, 0, 0, dp(10)));

        EditText knowledgePointInput = input("知识点（如：二次函数最值）", InputType.TYPE_CLASS_TEXT);
        knowledgePointInput.setText(detail.knowledgePoint);
        form.addView(knowledgePointInput, marginParams(-1, dp(52), 0, 0, 0, dp(10)));

        EditText errorTagsInput = input("错因标签（如：审题错误、计算失误）", InputType.TYPE_CLASS_TEXT);
        errorTagsInput.setText(detail.errorTags);
        form.addView(errorTagsInput, marginParams(-1, dp(52), 0, 0, 0, dp(10)));

        Button difficultyButton = difficultySelectorButton(detail.difficulty);
        form.addView(difficultyButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        Button uploadImageButton = new Button(this);
        uploadImageButton.setText("上传图片");
        stylePrimaryButton(uploadImageButton);
        uploadImageButton.setOnClickListener(view -> openImagePicker(detail.id, status, uploadImageButton));

        Button cameraUploadButton = new Button(this);
        cameraUploadButton.setText("拍照上传");
        styleSecondaryButton(cameraUploadButton);
        cameraUploadButton.setOnClickListener(view -> openCameraForUpload(detail.id, status, cameraUploadButton));

        LinearLayout imageActions = new LinearLayout(this);
        imageActions.setOrientation(LinearLayout.HORIZONTAL);
        imageActions.addView(uploadImageButton, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams cameraParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        cameraParams.setMargins(dp(10), 0, 0, 0);
        imageActions.addView(cameraUploadButton, cameraParams);

        LinearLayout imageManageBlock = titledActionBlock("图片管理", "在编辑状态下上传或拍照补充错题图片");
        imageManageBlock.addView(imageActions, marginParams(-1, dp(48), 0, dp(10), 0, 0));
        form.addView(imageManageBlock, marginParams(-1, -2, 0, 0, 0, dp(10)));

        List<MistakeImage> existingImages = validMistakeImages(detail.images);
        if (existingImages.isEmpty()) {
            form.addView(sectionBlock("已有图片", "暂无图片"),
                    marginParams(-1, -2, 0, 0, 0, dp(10)));
        } else {
            for (int index = 0; index < existingImages.size(); index++) {
                addMistakeImageBlock(
                        form,
                        detail.id,
                        existingImages.get(index),
                        index,
                        existingImages.size(),
                        status,
                        true
                );
            }
        }

        Button saveButton = new Button(this);
        saveButton.setText("保存");
        stylePrimaryButton(saveButton);
        root.addView(saveButton, marginParams(-1, dp(52), 0, dp(12), 0, 0));

        saveButton.setOnClickListener(view -> {
            String mistakeTitle = titleInput.getText().toString().trim();
            String content = contentInput.getText().toString().trim();
            String chapter = chapterInput.getText().toString().trim();
            String knowledgePoint = knowledgePointInput.getText().toString().trim();
            String errorTags = errorTagsInput.getText().toString().trim();
            String difficulty = normalizeDifficultyValue(String.valueOf(difficultyButton.getTag()));

            if (mistakeTitle.isEmpty()) {
                status.setTextColor(ERROR);
                status.setText("题目不能为空");
                return;
            }

            saveButton.setEnabled(false);
            saveButton.setText("保存中...");
            titleInput.setEnabled(false);
            contentInput.setEnabled(false);
            chapterInput.setEnabled(false);
            knowledgePointInput.setEnabled(false);
            errorTagsInput.setEnabled(false);
            difficultyButton.setEnabled(false);
            uploadImageButton.setEnabled(false);
            cameraUploadButton.setEnabled(false);
            status.setTextColor(TEXT_SECONDARY);
            status.setText("保存中...");

            executor.execute(() -> {
                try {
                    apiClient.updateMistake(
                            detail.id,
                            mistakeTitle,
                            content,
                            "",
                            chapter,
                            knowledgePoint,
                            errorTags,
                            difficulty
                    );
                    runOnMain(() -> {
                        Toast.makeText(this, "保存成功", Toast.LENGTH_SHORT).show();
                        showMistakeDetailPage(detail.id, returnToReviewRecommendations, returnToProfile);
                    });
                } catch (ApiException | IOException | JSONException exception) {
                    runOnMain(() -> {
                        saveButton.setEnabled(true);
                        saveButton.setText("保存");
                        titleInput.setEnabled(true);
                        contentInput.setEnabled(true);
                        chapterInput.setEnabled(true);
                        knowledgePointInput.setEnabled(true);
                        errorTagsInput.setEnabled(true);
                        difficultyButton.setEnabled(true);
                        uploadImageButton.setEnabled(true);
                        cameraUploadButton.setEnabled(true);
                        status.setTextColor(ERROR);
                        status.setText(readableMessage(exception));
                    });
                }
            });
        });

        setContentViewWithBottomNav(root, returnToProfile ? NavTab.PROFILE : NavTab.NOTEBOOKS);
    }

    private void loadDetailImage(String imageUrl, ImageView imageView, TextView imageStatus) {
        if (!hasUsableImageReference(imageUrl)) {
            imageStatus.setVisibility(View.GONE);
            imageView.setVisibility(View.GONE);
            return;
        }
        executor.execute(() -> {
            try {
                Bitmap bitmap = apiClient.loadBitmap(imageUrl);
                runOnMain(() -> {
                    if (bitmap == null) {
                        imageStatus.setText("图片加载失败");
                        imageStatus.setTextColor(ERROR);
                        return;
                    }
                    imageStatus.setVisibility(View.GONE);
                    imageView.setImageBitmap(bitmap);
                    imageView.setVisibility(View.VISIBLE);
                });
            } catch (IOException exception) {
                runOnMain(() -> {
                    imageStatus.setText("图片加载失败");
                    imageStatus.setTextColor(ERROR);
                });
            }
        });
    }

    private View sectionBlock(String label, String value) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(16), dp(14), dp(16), dp(14));
        applyCardStyle(block);

        TextView labelView = text(label, 14, GREEN_DARK);
        labelView.setTypeface(null, android.graphics.Typeface.BOLD);
        block.addView(labelView, matchWrap());

        TextView valueView = text(value, 16, TEXT_PRIMARY);
        valueView.setLineSpacing(dp(2), 1.0f);
        block.addView(valueView, marginParams(-1, -2, 0, dp(6), 0, 0));
        return block;
    }

    private String displayNotebookName(Notebook notebook) {
        return notebook.name.isEmpty() ? "未命名错题本" : notebook.name;
    }

    private String previewText(String content) {
        String compact = content == null ? "" : content.trim().replace('\n', ' ');
        if (compact.isEmpty()) {
            return "暂无内容预览";
        }
        if (compact.length() <= 80) {
            return compact;
        }
        return compact.substring(0, 80) + "...";
    }

    private String mistakeMeta(Mistake mistake) {
        List<String> parts = new ArrayList<>();
        if (mistake.hasForgettingProbability) {
            parts.add("遗忘概率 " + formatProbability(mistake.forgettingProbability));
        }
        if (mistake.reviewCount >= 0) {
            parts.add("复习次数 " + mistake.reviewCount);
        }
        if (mistake.mistakeCount >= 0) {
            parts.add("错误次数 " + mistake.mistakeCount);
        }
        if (parts.isEmpty()) {
            return "暂无复习数据";
        }

        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                builder.append(" · ");
            }
            builder.append(parts.get(index));
        }
        return builder.toString();
    }

    private String recommendationMeta(ReviewRecommendation recommendation) {
        List<String> parts = new ArrayList<>();
        if (recommendation.hasForgettingProbability) {
            parts.add("遗忘概率 " + formatProbability(recommendation.forgettingProbability));
        }
        if (recommendation.reviewCount >= 0) {
            parts.add("复习次数 " + recommendation.reviewCount);
        }
        if (recommendation.mistakeCount >= 0) {
            parts.add("错误次数 " + recommendation.mistakeCount);
        }
        if (parts.isEmpty()) {
            return "暂无复习数据";
        }

        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                builder.append(" · ");
            }
            builder.append(parts.get(index));
        }
        return builder.toString();
    }

    private TextView recommendationReasonView(ReviewRecommendation recommendation) {
        TextView reason = text("推荐原因：" + recommendation.recommendationReason, 13, GREEN_DARK);
        reason.setTypeface(null, android.graphics.Typeface.BOLD);
        reason.setPadding(dp(10), dp(7), dp(10), dp(7));
        reason.setBackground(roundedBackground(GREEN_MUTED, GREEN_BORDER, 12));
        return reason;
    }

    private String notebookMasteryText(NotebookMastery mastery) {
        List<String> parts = new ArrayList<>();
        if (mastery.hasMastery) {
            parts.add("掌握度：" + mastery.mastery + "%");
        }
        if (mastery.mistakeCount >= 0) {
            parts.add("错题数：" + mastery.mistakeCount);
        }
        if (mastery.hasAverageForgettingProbability) {
            parts.add("平均遗忘率：" + formatProbability(mastery.averageForgettingProbability));
        }
        if (parts.isEmpty()) {
            return "掌握度暂无";
        }

        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                builder.append(" · ");
            }
            builder.append(parts.get(index));
        }
        return builder.toString();
    }

    private String detailMeta(MistakeDetail detail) {
        List<String> parts = new ArrayList<>();
        if (detail.hasForgettingProbability) {
            parts.add("遗忘概率 " + formatProbability(detail.forgettingProbability));
        }
        if (detail.reviewCount >= 0) {
            parts.add("复习次数 " + detail.reviewCount);
        }
        if (detail.mistakeCount >= 0) {
            parts.add("错误次数 " + detail.mistakeCount);
        }
        if (parts.isEmpty()) {
            return "暂无复习数据";
        }

        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                builder.append("\n");
            }
            builder.append(parts.get(index));
        }
        return builder.toString();
    }

    private String classificationText(
            String chapter,
            String knowledgePoint,
            String errorTags,
            String difficultyLabel,
            String separator
    ) {
        List<String> parts = new ArrayList<>();
        if (chapter != null && !chapter.trim().isEmpty()) {
            parts.add("章节 " + chapter.trim());
        }
        if (knowledgePoint != null && !knowledgePoint.trim().isEmpty()) {
            parts.add("知识点 " + knowledgePoint.trim());
        }
        if (errorTags != null && !errorTags.trim().isEmpty()) {
            parts.add("错因 " + errorTags.trim());
        }
        parts.add("难度 " + (difficultyLabel == null || difficultyLabel.trim().isEmpty()
                ? DIFFICULTY_LABELS[1]
                : difficultyLabel.trim()));

        StringBuilder builder = new StringBuilder();
        for (int index = 0; index < parts.size(); index++) {
            if (index > 0) {
                builder.append(separator);
            }
            builder.append(parts.get(index));
        }
        return builder.toString();
    }

    private Button difficultySelectorButton(String initialDifficulty) {
        Button button = new Button(this);
        styleSecondaryButton(button);
        setDifficultyButtonValue(button, initialDifficulty);
        button.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle("选择难度")
                .setSingleChoiceItems(
                        DIFFICULTY_LABELS,
                        difficultyIndex(String.valueOf(button.getTag())),
                        (dialog, which) -> {
                            setDifficultyButtonValue(button, DIFFICULTY_VALUES[which]);
                            dialog.dismiss();
                        }
                )
                .show());
        return button;
    }

    private void setDifficultyButtonValue(Button button, String value) {
        String normalized = normalizeDifficultyValue(value);
        button.setTag(normalized);
        button.setText("难度：" + difficultyLabel(normalized));
    }

    private static String normalizeDifficultyValue(String value) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if ("easy".equals(normalized) || "简单".equals(normalized)) {
            return "easy";
        }
        if ("hard".equals(normalized) || "困难".equals(normalized)) {
            return "hard";
        }
        return "normal";
    }

    private static String difficultyLabel(String value) {
        String normalized = normalizeDifficultyValue(value);
        for (int index = 0; index < DIFFICULTY_VALUES.length; index++) {
            if (DIFFICULTY_VALUES[index].equals(normalized)) {
                return DIFFICULTY_LABELS[index];
            }
        }
        return DIFFICULTY_LABELS[1];
    }

    private static int difficultyIndex(String value) {
        String normalized = normalizeDifficultyValue(value);
        for (int index = 0; index < DIFFICULTY_VALUES.length; index++) {
            if (DIFFICULTY_VALUES[index].equals(normalized)) {
                return index;
            }
        }
        return 1;
    }

    private static String readKnowledgePoint(JSONObject object) {
        String value = object.optString("knowledge_point", "");
        return value.isEmpty() ? object.optString("knowledgePoint", "") : value;
    }

    private static String readErrorTags(JSONObject object) {
        String value = object.optString("error_tags", "");
        return value.isEmpty() ? object.optString("errorTags", "") : value;
    }

    private static String readDifficultyLabel(JSONObject object) {
        String value = object.optString("difficulty_label", "");
        if (value.isEmpty()) {
            value = object.optString("difficultyLabel", "");
        }
        return value.isEmpty() ? difficultyLabel(object.optString("difficulty", "normal")) : value;
    }

    private String formatProbability(double value) {
        double percent = value <= 1.0 ? value * 100.0 : value;
        double rounded = Math.round(percent * 10.0) / 10.0;
        if (Math.abs(rounded - Math.round(rounded)) < 0.001) {
            return ((int) Math.round(rounded)) + "%";
        }
        return rounded + "%";
    }

    private String reminderStatusText(boolean enabled, int hour, int minute) {
        String time = ReminderScheduler.formatTime(hour, minute);
        if (enabled) {
            if (needsNotificationPermission()) {
                return "当前状态：已开启，每天 " + time + "（需要允许通知权限）";
            }
            return "当前状态：已开启，每天 " + time;
        }
        return "当前状态：未开启，提醒时间 " + time;
    }

    private boolean needsNotificationPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED;
    }

    private LinearLayout baseRoot() {
        LinearLayout root = new DecorativeRoot(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        root.setAlpha(0f);
        root.setTranslationY(dp(8));
        root.post(() -> root.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(260)
                .setInterpolator(new DecelerateInterpolator())
                .start());
        return root;
    }

    private void setContentViewWithBottomNav(LinearLayout root, NavTab activeTab) {
        root.addView(bottomNavigation(activeTab), marginParams(-1, dp(62), 0, dp(10), 0, 0));
        setContentView(root);
    }

    private View bottomNavigation(NavTab activeTab) {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER);
        nav.setPadding(dp(8), dp(7), dp(8), dp(7));
        nav.setBackground(roundedBackground(CARD_BACKGROUND, GREEN_BORDER, 18));
        nav.setElevation(dp(6));

        nav.addView(bottomNavButton("我的", R.drawable.ic_nav_profile, activeTab == NavTab.PROFILE, view -> showHomePage()),
                new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout.LayoutParams centerParams = new LinearLayout.LayoutParams(0, -1, 1.15f);
        centerParams.setMargins(dp(8), 0, dp(8), 0);
        nav.addView(bottomNavButton("今日复习", R.drawable.ic_nav_review, activeTab == NavTab.REVIEW, view -> showReviewRecommendationsPage()),
                centerParams);
        nav.addView(bottomNavButton("错题本", R.drawable.ic_nav_notebooks, activeTab == NavTab.NOTEBOOKS, view -> showNotebookListPage()),
                new LinearLayout.LayoutParams(0, -1, 1f));
        return nav;
    }

    private Button bottomNavButton(String label, int iconResId, boolean active, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        styleButton(
                button,
                active ? GREEN_PRIMARY : GREEN_SOFT,
                active ? Color.WHITE : GREEN_DARK,
                active ? GREEN_PRIMARY : GREEN_BORDER
        );
        button.setTextSize(active ? 15 : 14);
        button.setGravity(Gravity.CENTER);
        button.setCompoundDrawablePadding(dp(2));
        Drawable icon = navIcon(iconResId, active ? Color.WHITE : GREEN_DARK);
        if (icon != null) {
            button.setCompoundDrawables(null, icon, null, null);
        }
        button.setOnClickListener(listener);
        return button;
    }

    private Drawable navIcon(int iconResId, int color) {
        Drawable icon = ResourcesCompat.getDrawable(getResources(), iconResId, getTheme());
        if (icon == null) {
            return null;
        }
        icon = icon.mutate();
        icon.setTint(color);
        int size = dp(18);
        icon.setBounds(0, 0, size, size);
        return icon;
    }

    private EditText input(String hint, int inputType) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setTextSize(16);
        editText.setInputType(inputType);
        editText.setTextColor(TEXT_PRIMARY);
        editText.setHintTextColor(TEXT_SECONDARY);
        editText.setSingleLine(false);
        editText.setPadding(dp(14), 0, dp(14), 0);
        editText.setBackground(roundedBackground(CARD_BACKGROUND, BORDER, 12));
        editText.setOnFocusChangeListener((view, hasFocus) -> {
            int strokeColor = hasFocus ? GREEN_PRIMARY : BORDER;
            int fillColor = hasFocus ? GREEN_MUTED : CARD_BACKGROUND;
            view.setBackground(roundedBackground(fillColor, strokeColor, 12));
            view.animate()
                    .scaleX(hasFocus ? 1.01f : 1f)
                    .scaleY(hasFocus ? 1.01f : 1f)
                    .setDuration(160)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        });
        return editText;
    }

    private TextView text(String value, int sp, int color) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(sp);
        textView.setTextColor(color);
        return textView;
    }

    private TextView pageTitle(String value) {
        TextView title = text(value, 26, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        return title;
    }

    private TextView statusText(String value) {
        TextView status = text(value, 15, TEXT_SECONDARY);
        status.setPadding(0, dp(2), 0, dp(2));
        return status;
    }

    private void applyCardStyle(View view) {
        view.setBackground(roundedBackground(CARD_BACKGROUND, BORDER, 14));
        view.setElevation(dp(2));
        view.post(() -> {
            if (view.isClickable()) {
                view.setBackground(interactiveBackground(
                        CARD_BACKGROUND,
                        BORDER,
                        14,
                        withAlpha(GREEN_PRIMARY, 34)
                ));
                attachPressAnimation(view, 0.985f);
            }
        });
    }

    private void stylePrimaryButton(Button button) {
        styleButton(button, GREEN_PRIMARY, Color.WHITE, GREEN_PRIMARY);
    }

    private void styleSecondaryButton(Button button) {
        styleButton(button, GREEN_SOFT, GREEN_DARK, GREEN_BORDER);
    }

    private void styleDangerButton(Button button) {
        styleButton(button, DANGER, Color.WHITE, DANGER);
    }

    private void styleWarningButton(Button button) {
        styleButton(button, WARNING, Color.WHITE, WARNING);
    }

    private void styleButton(Button button, int fillColor, int textColor, int strokeColor) {
        button.setTextSize(15);
        button.setTextColor(textColor);
        button.setAllCaps(false);
        button.setMinHeight(dp(44));
        button.setPadding(dp(14), 0, dp(14), 0);
        button.setBackground(interactiveBackground(fillColor, strokeColor, 12, withAlpha(strokeColor, 54)));
        button.setElevation(dp(2));
        attachPressAnimation(button, 0.965f);
    }

    private GradientDrawable roundedBackground(int fillColor, int strokeColor, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(radiusDp));
        drawable.setStroke(dp(1), strokeColor);
        return drawable;
    }

    private Drawable interactiveBackground(int fillColor, int strokeColor, int radiusDp, int rippleColor) {
        GradientDrawable content = roundedBackground(fillColor, strokeColor, radiusDp);
        GradientDrawable mask = roundedBackground(Color.WHITE, Color.TRANSPARENT, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachPressAnimation(View view, float pressedScale) {
        view.setOnTouchListener((touchedView, event) -> {
            if (!touchedView.isEnabled()) {
                return false;
            }

            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                touchedView.animate()
                        .scaleX(pressedScale)
                        .scaleY(pressedScale)
                        .alpha(0.92f)
                        .setDuration(90)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } else if (
                    event.getAction() == MotionEvent.ACTION_UP
                            || event.getAction() == MotionEvent.ACTION_CANCEL
                            || event.getAction() == MotionEvent.ACTION_OUTSIDE
            ) {
                touchedView.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(140)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            }
            return false;
        });
    }

    private int withAlpha(int color, int alpha) {
        return Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color));
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
    }

    private LinearLayout.LayoutParams marginParams(
            int width,
            int height,
            int left,
            int top,
            int right,
            int bottom
    ) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(left, top, right, bottom);
        params.gravity = Gravity.CENTER_HORIZONTAL;
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void runOnMain(Runnable runnable) {
        mainHandler.post(runnable);
    }

    private class DecorativeRoot extends LinearLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF leafBounds = new RectF();
        private final ValueAnimator animator;
        private float phase;

        DecorativeRoot(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipToPadding(false);

            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(dp(1));

            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(9000);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.RESTART);
            animator.setInterpolator(new AccelerateDecelerateInterpolator());
            animator.addUpdateListener(animation -> {
                phase = (float) animation.getAnimatedValue();
                invalidate();
            });
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!animator.isStarted()) {
                animator.start();
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            animator.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(SURFACE);
            drawDecorativePattern(canvas);
            super.onDraw(canvas);
        }

        private void drawDecorativePattern(Canvas canvas) {
            int width = getWidth();
            int height = getHeight();
            if (width <= 0 || height <= 0) {
                return;
            }

            float wave = (float) Math.sin(phase * Math.PI * 2);
            float counterWave = (float) Math.cos(phase * Math.PI * 2);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(GREEN_PRIMARY, 24));
            canvas.drawCircle(width - dp(36) + wave * dp(8), dp(72) + counterWave * dp(6), dp(92), paint);

            paint.setColor(withAlpha(MINT_ACCENT, 22));
            canvas.drawCircle(dp(14) + counterWave * dp(7), height - dp(70) + wave * dp(8), dp(118), paint);

            paint.setColor(withAlpha(SKY_ACCENT, 18));
            canvas.drawCircle(width * 0.72f + counterWave * dp(6), height * 0.42f, dp(38), paint);

            paint.setColor(withAlpha(WARM_ACCENT, 42));
            for (int index = 0; index < 6; index++) {
                float dotX = dp(28) + index * dp(28);
                float dotY = dp(114) + (float) Math.sin(phase * Math.PI * 2 + index) * dp(4);
                canvas.drawCircle(dotX, dotY, dp(index % 2 == 0 ? 3 : 2), paint);
            }

            drawLeaf(canvas, width - dp(62), dp(76), dp(64), dp(30), withAlpha(GREEN_DARK, 52), 28 + wave * 4);
            drawLeaf(canvas, dp(54), height - dp(84), dp(76), dp(34), withAlpha(MINT_ACCENT, 48), -24 + counterWave * 4);
            drawLeaf(canvas, width - dp(86), height - dp(92), dp(48), dp(22), withAlpha(GREEN_PRIMARY, 34), 18);
        }

        private void drawLeaf(
                Canvas canvas,
                float centerX,
                float centerY,
                float width,
                float height,
                int color,
                float rotation
        ) {
            strokePaint.setColor(color);
            canvas.save();
            canvas.rotate(rotation, centerX, centerY);
            leafBounds.set(
                    centerX - width / 2f,
                    centerY - height / 2f,
                    centerX + width / 2f,
                    centerY + height / 2f
            );
            canvas.drawOval(leafBounds, strokePaint);
            canvas.drawLine(centerX - width * 0.32f, centerY, centerX + width * 0.32f, centerY, strokePaint);
            canvas.restore();
        }
    }

    private class CreateImageEditorView extends View {
        private static final int TOUCH_NONE = 0;
        private static final int TOUCH_MOVE = 1;
        private static final int TOUCH_LEFT = 2;
        private static final int TOUCH_TOP = 4;
        private static final int TOUCH_RIGHT = 8;
        private static final int TOUCH_BOTTOM = 16;

        private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cropStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF imageBounds = new RectF();
        private final RectF cropRect = new RectF();
        private final RectF mappedCropRect = new RectF();
        private Bitmap bitmap;
        private int touchMode = TOUCH_NONE;
        private float lastTouchX;
        private float lastTouchY;
        private boolean cropChanged;
        private boolean rotated;

        CreateImageEditorView(Context context) {
            super(context);
            setBackgroundColor(Color.rgb(17, 24, 39));
            overlayPaint.setColor(withAlpha(Color.BLACK, 138));
            cropStrokePaint.setStyle(Paint.Style.STROKE);
            cropStrokePaint.setStrokeWidth(dp(2));
            cropStrokePaint.setColor(Color.WHITE);
            gridPaint.setStyle(Paint.Style.STROKE);
            gridPaint.setStrokeWidth(dp(1));
            gridPaint.setColor(withAlpha(Color.WHITE, 150));
            handlePaint.setStyle(Paint.Style.STROKE);
            handlePaint.setStrokeWidth(dp(4));
            handlePaint.setStrokeCap(Paint.Cap.SQUARE);
            handlePaint.setColor(GREEN_SOFT);
        }

        void setBitmap(Bitmap bitmap) {
            releaseBitmap();
            this.bitmap = bitmap;
            resetCropRect();
            invalidate();
        }

        void rotateClockwise() {
            if (bitmap == null) {
                return;
            }
            Bitmap rotatedBitmap = rotateBitmap(bitmap, 90);
            if (rotatedBitmap != bitmap) {
                bitmap.recycle();
            }
            bitmap = rotatedBitmap;
            rotated = true;
            resetCropRect();
            invalidate();
        }

        boolean hasEdits() {
            return rotated || cropChanged;
        }

        Bitmap createEditedBitmap() {
            if (bitmap == null) {
                throw new IllegalStateException("No bitmap");
            }
            int left = Math.max(0, Math.min(bitmap.getWidth() - 1, Math.round(cropRect.left)));
            int top = Math.max(0, Math.min(bitmap.getHeight() - 1, Math.round(cropRect.top)));
            int right = Math.max(left + 1, Math.min(bitmap.getWidth(), Math.round(cropRect.right)));
            int bottom = Math.max(top + 1, Math.min(bitmap.getHeight(), Math.round(cropRect.bottom)));
            return Bitmap.createBitmap(bitmap, left, top, right - left, bottom - top);
        }

        void releaseBitmap() {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            bitmap = null;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (bitmap == null) {
                return;
            }
            updateImageBounds();
            canvas.drawBitmap(bitmap, null, imageBounds, imagePaint);
            mapCropRect();
            drawCropOverlay(canvas);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (bitmap == null) {
                return false;
            }
            updateImageBounds();
            mapCropRect();
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    touchMode = hitTest(event.getX(), event.getY());
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    return touchMode != TOUCH_NONE;
                case MotionEvent.ACTION_MOVE:
                    if (touchMode == TOUCH_NONE) {
                        return false;
                    }
                    moveCrop(event.getX(), event.getY());
                    lastTouchX = event.getX();
                    lastTouchY = event.getY();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    touchMode = TOUCH_NONE;
                    return true;
                default:
                    return super.onTouchEvent(event);
            }
        }

        private void resetCropRect() {
            if (bitmap == null) {
                cropRect.setEmpty();
                return;
            }
            cropRect.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
        }

        private void updateImageBounds() {
            if (bitmap == null || getWidth() <= 0 || getHeight() <= 0) {
                imageBounds.setEmpty();
                return;
            }
            float availableWidth = getWidth() - getPaddingLeft() - getPaddingRight();
            float availableHeight = getHeight() - getPaddingTop() - getPaddingBottom();
            float scale = Math.min(availableWidth / bitmap.getWidth(), availableHeight / bitmap.getHeight());
            float width = bitmap.getWidth() * scale;
            float height = bitmap.getHeight() * scale;
            float left = getPaddingLeft() + (availableWidth - width) / 2f;
            float top = getPaddingTop() + (availableHeight - height) / 2f;
            imageBounds.set(left, top, left + width, top + height);
        }

        private void mapCropRect() {
            if (bitmap == null || imageBounds.isEmpty()) {
                mappedCropRect.setEmpty();
                return;
            }
            float scaleX = imageBounds.width() / bitmap.getWidth();
            float scaleY = imageBounds.height() / bitmap.getHeight();
            mappedCropRect.set(
                    imageBounds.left + cropRect.left * scaleX,
                    imageBounds.top + cropRect.top * scaleY,
                    imageBounds.left + cropRect.right * scaleX,
                    imageBounds.top + cropRect.bottom * scaleY
            );
        }

        private void drawCropOverlay(Canvas canvas) {
            canvas.drawRect(imageBounds.left, imageBounds.top, imageBounds.right, mappedCropRect.top, overlayPaint);
            canvas.drawRect(imageBounds.left, mappedCropRect.bottom, imageBounds.right, imageBounds.bottom, overlayPaint);
            canvas.drawRect(imageBounds.left, mappedCropRect.top, mappedCropRect.left, mappedCropRect.bottom, overlayPaint);
            canvas.drawRect(mappedCropRect.right, mappedCropRect.top, imageBounds.right, mappedCropRect.bottom, overlayPaint);

            canvas.drawRect(mappedCropRect, cropStrokePaint);
            float thirdWidth = mappedCropRect.width() / 3f;
            float thirdHeight = mappedCropRect.height() / 3f;
            canvas.drawLine(mappedCropRect.left + thirdWidth, mappedCropRect.top, mappedCropRect.left + thirdWidth,
                    mappedCropRect.bottom, gridPaint);
            canvas.drawLine(mappedCropRect.left + thirdWidth * 2f, mappedCropRect.top,
                    mappedCropRect.left + thirdWidth * 2f, mappedCropRect.bottom, gridPaint);
            canvas.drawLine(mappedCropRect.left, mappedCropRect.top + thirdHeight, mappedCropRect.right,
                    mappedCropRect.top + thirdHeight, gridPaint);
            canvas.drawLine(mappedCropRect.left, mappedCropRect.top + thirdHeight * 2f, mappedCropRect.right,
                    mappedCropRect.top + thirdHeight * 2f, gridPaint);

            float handle = dp(26);
            canvas.drawLine(mappedCropRect.left, mappedCropRect.top, mappedCropRect.left + handle,
                    mappedCropRect.top, handlePaint);
            canvas.drawLine(mappedCropRect.left, mappedCropRect.top, mappedCropRect.left,
                    mappedCropRect.top + handle, handlePaint);
            canvas.drawLine(mappedCropRect.right, mappedCropRect.top, mappedCropRect.right - handle,
                    mappedCropRect.top, handlePaint);
            canvas.drawLine(mappedCropRect.right, mappedCropRect.top, mappedCropRect.right,
                    mappedCropRect.top + handle, handlePaint);
            canvas.drawLine(mappedCropRect.left, mappedCropRect.bottom, mappedCropRect.left + handle,
                    mappedCropRect.bottom, handlePaint);
            canvas.drawLine(mappedCropRect.left, mappedCropRect.bottom, mappedCropRect.left,
                    mappedCropRect.bottom - handle, handlePaint);
            canvas.drawLine(mappedCropRect.right, mappedCropRect.bottom, mappedCropRect.right - handle,
                    mappedCropRect.bottom, handlePaint);
            canvas.drawLine(mappedCropRect.right, mappedCropRect.bottom, mappedCropRect.right,
                    mappedCropRect.bottom - handle, handlePaint);
        }

        private int hitTest(float x, float y) {
            float touchSlop = dp(28);
            int mode = TOUCH_NONE;
            if (Math.abs(x - mappedCropRect.left) <= touchSlop) {
                mode |= TOUCH_LEFT;
            }
            if (Math.abs(x - mappedCropRect.right) <= touchSlop) {
                mode |= TOUCH_RIGHT;
            }
            if (Math.abs(y - mappedCropRect.top) <= touchSlop) {
                mode |= TOUCH_TOP;
            }
            if (Math.abs(y - mappedCropRect.bottom) <= touchSlop) {
                mode |= TOUCH_BOTTOM;
            }
            RectF expanded = new RectF(mappedCropRect);
            expanded.inset(-touchSlop, -touchSlop);
            if (mode != TOUCH_NONE && expanded.contains(x, y)) {
                return mode;
            }
            if (mappedCropRect.contains(x, y)) {
                return TOUCH_MOVE;
            }
            return TOUCH_NONE;
        }

        private void moveCrop(float x, float y) {
            if (bitmap == null || imageBounds.isEmpty()) {
                return;
            }
            float dx = (x - lastTouchX) * bitmap.getWidth() / imageBounds.width();
            float dy = (y - lastTouchY) * bitmap.getHeight() / imageBounds.height();
            RectF next = new RectF(cropRect);
            if (touchMode == TOUCH_MOVE) {
                next.offset(dx, dy);
                if (next.left < 0) {
                    next.offset(-next.left, 0);
                }
                if (next.top < 0) {
                    next.offset(0, -next.top);
                }
                if (next.right > bitmap.getWidth()) {
                    next.offset(bitmap.getWidth() - next.right, 0);
                }
                if (next.bottom > bitmap.getHeight()) {
                    next.offset(0, bitmap.getHeight() - next.bottom);
                }
            } else {
                if ((touchMode & TOUCH_LEFT) != 0) {
                    next.left += dx;
                }
                if ((touchMode & TOUCH_RIGHT) != 0) {
                    next.right += dx;
                }
                if ((touchMode & TOUCH_TOP) != 0) {
                    next.top += dy;
                }
                if ((touchMode & TOUCH_BOTTOM) != 0) {
                    next.bottom += dy;
                }
                clampResizeRect(next);
            }
            if (!rectEquals(cropRect, next)) {
                cropRect.set(next);
                cropChanged = true;
                invalidate();
            }
        }

        private void clampResizeRect(RectF rect) {
            float minWidth = Math.min(bitmap.getWidth(), Math.max(40f, dp(56) * bitmap.getWidth() / imageBounds.width()));
            float minHeight = Math.min(bitmap.getHeight(), Math.max(40f, dp(56) * bitmap.getHeight() / imageBounds.height()));

            rect.left = Math.max(0, Math.min(rect.left, bitmap.getWidth()));
            rect.right = Math.max(0, Math.min(rect.right, bitmap.getWidth()));
            rect.top = Math.max(0, Math.min(rect.top, bitmap.getHeight()));
            rect.bottom = Math.max(0, Math.min(rect.bottom, bitmap.getHeight()));

            if (rect.width() < minWidth) {
                if ((touchMode & TOUCH_LEFT) != 0) {
                    rect.left = rect.right - minWidth;
                } else {
                    rect.right = rect.left + minWidth;
                }
            }
            if (rect.height() < minHeight) {
                if ((touchMode & TOUCH_TOP) != 0) {
                    rect.top = rect.bottom - minHeight;
                } else {
                    rect.bottom = rect.top + minHeight;
                }
            }

            if (rect.left < 0) {
                rect.left = 0;
            }
            if (rect.top < 0) {
                rect.top = 0;
            }
            if (rect.right > bitmap.getWidth()) {
                rect.right = bitmap.getWidth();
            }
            if (rect.bottom > bitmap.getHeight()) {
                rect.bottom = bitmap.getHeight();
            }
            if (rect.right <= rect.left) {
                rect.right = Math.min(bitmap.getWidth(), rect.left + minWidth);
            }
            if (rect.bottom <= rect.top) {
                rect.bottom = Math.min(bitmap.getHeight(), rect.top + minHeight);
            }
        }

        private boolean rectEquals(RectF first, RectF second) {
            return Math.abs(first.left - second.left) < 0.5f
                    && Math.abs(first.top - second.top) < 0.5f
                    && Math.abs(first.right - second.right) < 0.5f
                    && Math.abs(first.bottom - second.bottom) < 0.5f;
        }
    }

    private String readableMessage(Exception exception) {
        if (exception instanceof IOException) {
            return "网络异常，请稍后重试";
        }
        if (exception instanceof JSONException) {
            return "数据解析失败，请稍后重试";
        }
        String message = exception.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return "请求失败，请稍后重试";
        }
        return message;
    }

    private interface NotebookNameCallback {
        void onNameConfirmed(String name);
    }

    private interface ImageEditResultCallback {
        void onImageEditCompleted(
                CreateImageEditRequest request,
                Uri finalUri,
                File generatedFile,
                boolean edited
        );

        void onImageEditCanceled(CreateImageEditRequest request);
    }

    private static class CreateImageEditRequest {
        final Uri uri;
        final String sourceLabel;
        final File sourceFile;

        CreateImageEditRequest(Uri uri, String sourceLabel, File sourceFile) {
            this.uri = uri;
            this.sourceLabel = sourceLabel;
            this.sourceFile = sourceFile;
        }

        void deleteSourceFile() {
            if (sourceFile != null && sourceFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                sourceFile.delete();
            }
        }
    }

    private static class EditedImageUpload {
        final Uri uri;
        final File sourceFile;
        final File generatedFile;

        EditedImageUpload(Uri uri, File sourceFile, File generatedFile) {
            this.uri = uri;
            this.sourceFile = sourceFile;
            this.generatedFile = generatedFile;
        }

        void deleteTemporaryFiles() {
            if (sourceFile != null && sourceFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                sourceFile.delete();
            }
            if (generatedFile != null && generatedFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                generatedFile.delete();
            }
        }
    }

    private static class PendingMistakeImage {
        final Uri uri;
        final String sourceLabel;
        final File sourceFile;
        final List<File> generatedFiles = new ArrayList<>();

        PendingMistakeImage(Uri uri, String sourceLabel, File sourceFile) {
            this.uri = uri;
            this.sourceLabel = sourceLabel;
            this.sourceFile = sourceFile;
        }

        void deleteTemporaryFiles() {
            if (sourceFile != null && sourceFile.exists()) {
                //noinspection ResultOfMethodCallIgnored
                sourceFile.delete();
            }
            for (File file : generatedFiles) {
                if (file.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
            generatedFiles.clear();
        }
    }

    private static class Notebook {
        final int id;
        final String name;

        Notebook(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private static class NotebookMastery {
        final boolean hasMastery;
        final int mastery;
        final int mistakeCount;
        final boolean hasAverageForgettingProbability;
        final double averageForgettingProbability;

        NotebookMastery(
                boolean hasMastery,
                int mastery,
                int mistakeCount,
                boolean hasAverageForgettingProbability,
                double averageForgettingProbability
        ) {
            this.hasMastery = hasMastery;
            this.mastery = mastery;
            this.mistakeCount = mistakeCount;
            this.hasAverageForgettingProbability = hasAverageForgettingProbability;
            this.averageForgettingProbability = averageForgettingProbability;
        }
    }

    private static class StatsOverview {
        final int notebookCount;
        final int mistakeCount;
        final int reviewCountTotal;
        final int mistakeCountTotal;
        final int highRiskCount;
        final double averageForgettingProbability;
        final int averageMastery;
        final int todayReviewCount;
        final int weekNewMistakeCount;
        final int weekReviewCount;

        StatsOverview(
                int notebookCount,
                int mistakeCount,
                int reviewCountTotal,
                int mistakeCountTotal,
                int highRiskCount,
                double averageForgettingProbability,
                int averageMastery,
                int todayReviewCount,
                int weekNewMistakeCount,
                int weekReviewCount
        ) {
            this.notebookCount = notebookCount;
            this.mistakeCount = mistakeCount;
            this.reviewCountTotal = reviewCountTotal;
            this.mistakeCountTotal = mistakeCountTotal;
            this.highRiskCount = highRiskCount;
            this.averageForgettingProbability = averageForgettingProbability;
            this.averageMastery = averageMastery;
            this.todayReviewCount = todayReviewCount;
            this.weekNewMistakeCount = weekNewMistakeCount;
            this.weekReviewCount = weekReviewCount;
        }
    }

    private static class ProfileOverview {
        final String username;
        final int streakDays;
        final int todayTaskCount;
        final int todayReviewCount;
        final int totalReviewProgress;
        final int reviewedMistakeCount;
        final int mistakeCount;
        final int favoriteCount;
        final List<Mistake> favoriteMistakes;

        ProfileOverview(
                String username,
                int streakDays,
                int todayTaskCount,
                int todayReviewCount,
                int totalReviewProgress,
                int reviewedMistakeCount,
                int mistakeCount,
                int favoriteCount,
                List<Mistake> favoriteMistakes
        ) {
            this.username = username;
            this.streakDays = streakDays;
            this.todayTaskCount = todayTaskCount;
            this.todayReviewCount = todayReviewCount;
            this.totalReviewProgress = totalReviewProgress;
            this.reviewedMistakeCount = reviewedMistakeCount;
            this.mistakeCount = mistakeCount;
            this.favoriteCount = favoriteCount;
            this.favoriteMistakes = favoriteMistakes;
        }
    }

    private static class Mistake {
        final int id;
        final String title;
        final String content;
        final String subject;
        final String chapter;
        final String knowledgePoint;
        final String errorTags;
        final String difficulty;
        final String difficultyLabel;
        final boolean hasForgettingProbability;
        final double forgettingProbability;
        final int reviewCount;
        final int mistakeCount;
        final boolean isFavorite;

        Mistake(
                int id,
                String title,
                String content,
                String subject,
                String chapter,
                String knowledgePoint,
                String errorTags,
                String difficulty,
                String difficultyLabel,
                boolean hasForgettingProbability,
                double forgettingProbability,
                int reviewCount,
                int mistakeCount,
                boolean isFavorite
        ) {
            this.id = id;
            this.title = title;
            this.content = content;
            this.subject = subject;
            this.chapter = chapter;
            this.knowledgePoint = knowledgePoint;
            this.errorTags = errorTags;
            this.difficulty = difficulty;
            this.difficultyLabel = difficultyLabel;
            this.hasForgettingProbability = hasForgettingProbability;
            this.forgettingProbability = forgettingProbability;
            this.reviewCount = reviewCount;
            this.mistakeCount = mistakeCount;
            this.isFavorite = isFavorite;
        }
    }

    private static class ReviewRecommendation {
        final int id;
        final String title;
        final String content;
        final String imageUrl;
        final String notebookName;
        final String subject;
        final String chapter;
        final String knowledgePoint;
        final String errorTags;
        final String difficulty;
        final String difficultyLabel;
        final boolean hasForgettingProbability;
        final double forgettingProbability;
        final int reviewCount;
        final int mistakeCount;
        final String recommendationReason;
        final List<String> recommendationReasons;
        final boolean isFavorite;

        ReviewRecommendation(
                int id,
                String title,
                String content,
                String imageUrl,
                String notebookName,
                String subject,
                String chapter,
                String knowledgePoint,
                String errorTags,
                String difficulty,
                String difficultyLabel,
                boolean hasForgettingProbability,
                double forgettingProbability,
                int reviewCount,
                int mistakeCount,
                String recommendationReason,
                List<String> recommendationReasons,
                boolean isFavorite
        ) {
            this.id = id;
            this.title = title;
            this.content = content;
            this.imageUrl = imageUrl;
            this.notebookName = notebookName;
            this.subject = subject;
            this.chapter = chapter;
            this.knowledgePoint = knowledgePoint;
            this.errorTags = errorTags;
            this.difficulty = difficulty;
            this.difficultyLabel = difficultyLabel;
            this.hasForgettingProbability = hasForgettingProbability;
            this.forgettingProbability = forgettingProbability;
            this.reviewCount = reviewCount;
            this.mistakeCount = mistakeCount;
            this.recommendationReason = recommendationReason == null ? "" : recommendationReason;
            this.recommendationReasons = recommendationReasons == null
                    ? new ArrayList<>()
                    : recommendationReasons;
            this.isFavorite = isFavorite;
        }
    }

    private static class MistakeDetail {
        final int id;
        final String title;
        final String content;
        final String imageUrl;
        final List<MistakeImage> images;
        final String subject;
        final String chapter;
        final String knowledgePoint;
        final String errorTags;
        final String difficulty;
        final String difficultyLabel;
        final boolean hasForgettingProbability;
        final double forgettingProbability;
        final int reviewCount;
        final int mistakeCount;
        final String createdAt;
        final boolean isFavorite;

        MistakeDetail(
                int id,
                String title,
                String content,
                String imageUrl,
                List<MistakeImage> images,
                String subject,
                String chapter,
                String knowledgePoint,
                String errorTags,
                String difficulty,
                String difficultyLabel,
                boolean hasForgettingProbability,
                double forgettingProbability,
                int reviewCount,
                int mistakeCount,
                String createdAt,
                boolean isFavorite
        ) {
            this.id = id;
            this.title = title;
            this.content = content;
            this.imageUrl = imageUrl;
            this.images = images;
            this.subject = subject;
            this.chapter = chapter;
            this.knowledgePoint = knowledgePoint;
            this.errorTags = errorTags;
            this.difficulty = difficulty;
            this.difficultyLabel = difficultyLabel;
            this.hasForgettingProbability = hasForgettingProbability;
            this.forgettingProbability = forgettingProbability;
            this.reviewCount = reviewCount;
            this.mistakeCount = mistakeCount;
            this.createdAt = createdAt;
            this.isFavorite = isFavorite;
        }
    }

    private static class MistakeImage {
        final int id;
        final String imageUrl;

        MistakeImage(int id, String imageUrl) {
            this.id = id;
            this.imageUrl = imageUrl;
        }
    }

    private static class AiAnalysis {
        final int mistakeId;
        final String analysis;
        final List<String> possibleReasons;
        final List<String> studySuggestions;
        final String reviewPriority;

        AiAnalysis(
                int mistakeId,
                String analysis,
                List<String> possibleReasons,
                List<String> studySuggestions,
                String reviewPriority
        ) {
            this.mistakeId = mistakeId;
            this.analysis = analysis;
            this.possibleReasons = possibleReasons;
            this.studySuggestions = studySuggestions;
            this.reviewPriority = reviewPriority;
        }
    }

    private static class ApiException extends Exception {
        ApiException(String message) {
            super(message);
        }
    }

    private static class ApiClient {
        private static final String PREFS_NAME = "api_session";
        private static final String PREF_COOKIE = "cookie";
        private static final String COOKIE_KEY_ALIAS = "mistake_api_cookie_key";
        private static final String KEYSTORE_PROVIDER = "AndroidKeyStore";
        private static final String COOKIE_CIPHER = "AES/GCM/NoPadding";
        private static final int GCM_TAG_LENGTH_BITS = 128;

        private final Context appContext;
        private final SharedPreferences preferences;
        private String inMemoryCookie = "";

        ApiClient(Context context) {
            appContext = context.getApplicationContext();
            preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }

        void getMe() throws IOException, JSONException, ApiException {
            request("GET", "/api/me", null);
        }

        ProfileOverview getProfile() throws IOException, JSONException, ApiException {
            JSONObject response = request("GET", "/api/profile", null);
            JSONObject data = response.getJSONObject("data");
            JSONObject user = data.optJSONObject("user");
            JSONObject stats = data.optJSONObject("stats");
            if (stats == null) {
                stats = new JSONObject();
            }

            List<Mistake> favoriteMistakes = new ArrayList<>();
            JSONArray favoriteArray = data.optJSONArray("favorite_mistakes");
            if (favoriteArray != null) {
                for (int index = 0; index < favoriteArray.length(); index++) {
                    JSONObject item = favoriteArray.optJSONObject(index);
                    if (item != null) {
                        favoriteMistakes.add(parseMistakeSummary(item));
                    }
                }
            }

            return new ProfileOverview(
                    user == null ? "" : user.optString("username", ""),
                    stats.optInt("streak_days"),
                    stats.optInt("today_task_count"),
                    stats.optInt("today_review_count"),
                    stats.optInt("total_review_progress"),
                    stats.optInt("reviewed_mistake_count"),
                    stats.optInt("mistake_count"),
                    stats.optInt("favorite_count"),
                    favoriteMistakes
            );
        }

        void login(String username, String password) throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("username", username);
            body.put("password", password);
            request("POST", "/api/login", body);
        }

        void register(String username, String password) throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("username", username);
            body.put("password", password);
            request("POST", "/api/register", body);
        }

        void logout() throws IOException, JSONException, ApiException {
            try {
                request("POST", "/api/logout", null);
            } finally {
                logoutClearSession();
            }
        }

        void createNotebook(String name) throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("name", name);
            request("POST", "/api/notebooks", body);
        }

        void updateNotebook(int notebookId, String name)
                throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("name", name);
            request("PUT", "/api/notebooks/" + notebookId, body);
        }

        void deleteNotebook(int notebookId) throws IOException, JSONException, ApiException {
            request("DELETE", "/api/notebooks/" + notebookId, null);
        }

        int createMistake(
                int notebookId,
                String title,
                String content,
                String subject,
                String chapter,
                String knowledgePoint,
                String errorTags,
                String difficulty
        )
                throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("title", title);
            body.put("content", content);
            body.put("subject", subject);
            body.put("chapter", chapter);
            body.put("knowledge_point", knowledgePoint);
            body.put("error_tags", errorTags);
            body.put("difficulty", difficulty);
            JSONObject response = request("POST", "/api/notebooks/" + notebookId + "/mistakes", body);
            JSONObject data = response.optJSONObject("data");
            if (data == null) {
                throw new ApiException("创建错题失败");
            }
            int mistakeId = data.optInt("id", data.optInt("mistake_id", -1));
            if (mistakeId <= 0) {
                throw new ApiException("创建错题失败");
            }
            return mistakeId;
        }

        void updateMistake(
                int mistakeId,
                String title,
                String content,
                String subject,
                String chapter,
                String knowledgePoint,
                String errorTags,
                String difficulty
        )
                throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("title", title);
            body.put("content", content);
            body.put("subject", subject);
            body.put("chapter", chapter);
            body.put("knowledge_point", knowledgePoint);
            body.put("error_tags", errorTags);
            body.put("difficulty", difficulty);
            request("PUT", "/api/mistakes/" + mistakeId, body);
        }

        void deleteMistake(int mistakeId) throws IOException, JSONException, ApiException {
            request("DELETE", "/api/mistakes/" + mistakeId, null);
        }

        void deleteMistakeImage(int imageId) throws IOException, JSONException, ApiException {
            request("DELETE", "/api/mistake-images/" + imageId, null);
        }

        void recordReviewFeedback(int mistakeId, String result)
                throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("result", result);
            request("POST", "/api/mistakes/" + mistakeId + "/review", body);
        }

        void setMistakeFavorite(int mistakeId, boolean favorite)
                throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("is_favorite", favorite);
            request("PUT", "/api/mistakes/" + mistakeId + "/favorite", body);
        }

        void uploadMistakeImage(int mistakeId, Uri imageUri)
                throws IOException, JSONException, ApiException {
            String boundary = "----MistakeAppBoundary" + System.currentTimeMillis();
            HttpURLConnection connection = (HttpURLConnection) new URL(
                    API_BASE_URL + "/api/mistakes/" + mistakeId + "/image"
            ).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setDoOutput(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

            String cookie = readSessionCookie();
            if (cookie != null && !cookie.isEmpty()) {
                connection.setRequestProperty("Cookie", cookie);
            }

            try {
                try (OutputStream outputStream = connection.getOutputStream()) {
                    writeUtf8(outputStream, "--" + boundary + "\r\n");
                    writeUtf8(
                            outputStream,
                            "Content-Disposition: form-data; name=\"image\"; filename=\""
                                    + escapeMultipartFileName(resolveImageFileName(imageUri))
                                    + "\"\r\n"
                    );
                    writeUtf8(outputStream, "Content-Type: " + resolveImageMimeType(imageUri) + "\r\n\r\n");

                    try (InputStream inputStream = appContext.getContentResolver().openInputStream(imageUri)) {
                        if (inputStream == null) {
                            throw new IOException("无法读取图片");
                        }
                        byte[] buffer = new byte[8192];
                        int bytesRead;
                        while ((bytesRead = inputStream.read(buffer)) != -1) {
                            outputStream.write(buffer, 0, bytesRead);
                        }
                    }

                    writeUtf8(outputStream, "\r\n--" + boundary + "--\r\n");
                }

                int statusCode = connection.getResponseCode();
                saveCookies(connection.getHeaderFields());
                String responseBody = readBody(
                        statusCode >= 200 && statusCode < 400
                                ? connection.getInputStream()
                                : connection.getErrorStream()
                );
                parseResponse(statusCode, responseBody);
            } finally {
                connection.disconnect();
            }
        }

        List<Notebook> getNotebooks() throws IOException, JSONException, ApiException {
            JSONObject response = request("GET", "/api/notebooks", null);
            JSONArray data = response.getJSONArray("data");
            List<Notebook> notebooks = new ArrayList<>();
            for (int index = 0; index < data.length(); index++) {
                JSONObject item = data.getJSONObject(index);
                notebooks.add(new Notebook(
                        item.optInt("id"),
                        item.optString("name", item.optString("title", "未命名错题本"))
                ));
            }
            return notebooks;
        }

        NotebookMastery getNotebookMastery(int notebookId)
                throws IOException, JSONException, ApiException {
            JSONObject response = request("GET", "/api/notebooks/" + notebookId + "/mastery", null);
            JSONObject data = response.getJSONObject("data");
            boolean hasMastery = hasValue(data, "mastery");
            boolean hasAverageForgettingProbability = hasValue(data, "average_forgetting_probability");
            return new NotebookMastery(
                    hasMastery,
                    hasMastery ? data.optInt("mastery") : 0,
                    readOptionalInt(data, "mistake_count"),
                    hasAverageForgettingProbability,
                    hasAverageForgettingProbability
                            ? data.optDouble("average_forgetting_probability")
                            : 0.0
                    );
        }

        StatsOverview getStatsOverview() throws IOException, JSONException, ApiException {
            JSONObject response = request("GET", "/api/stats/overview", null);
            JSONObject data = response.getJSONObject("data");
            return new StatsOverview(
                    data.optInt("notebook_count"),
                    data.optInt("mistake_count"),
                    data.optInt("review_count_total"),
                    data.optInt("mistake_count_total"),
                    data.optInt("high_risk_count"),
                    data.optDouble("average_forgetting_probability"),
                    data.optInt("average_mastery"),
                    data.optInt("today_review_count"),
                    data.optInt("week_new_mistake_count"),
                    data.optInt("week_review_count")
            );
        }

        List<ReviewRecommendation> getReviewRecommendations(int limit)
                throws IOException, JSONException, ApiException {
            JSONObject response = request("GET", "/api/review/recommendations?limit=" + limit, null);
            JSONArray data = response.getJSONArray("data");
            List<ReviewRecommendation> recommendations = new ArrayList<>();
            for (int index = 0; index < data.length(); index++) {
                JSONObject item = data.getJSONObject(index);
                String title = item.optString("title", "");
                if (title.isEmpty()) {
                    title = item.optString("question", "未命名错题");
                }

                String content = item.optString("content", "");
                if (content.isEmpty()) {
                    content = item.optString("answer", "");
                }

                String imageUrl = normalizeImageReference(
                        item.optString("image_url", ""),
                        item.optString("image_path", "")
                );

                int mistakeId = item.optInt("id", item.optInt("mistake_id"));
                boolean hasForgettingProbability = hasValue(item, "forgetting_probability");
                int mistakeCount = readOptionalInt(item, "mistake_count");
                if (mistakeCount < 0) {
                    mistakeCount = readOptionalInt(item, "error_count");
                }
                List<String> recommendationReasons = readStringList(item, "recommendation_reasons");
                if (recommendationReasons.isEmpty()) {
                    recommendationReasons = readStringList(item, "recommendationReasons");
                }
                String recommendationReason = item.optString("recommendation_reason", "");
                if (recommendationReason.isEmpty()) {
                    recommendationReason = item.optString("recommendationReason", "");
                }
                if (recommendationReason.isEmpty()) {
                    recommendationReason = joinText(recommendationReasons, " · ");
                }

                recommendations.add(new ReviewRecommendation(
                        mistakeId,
                        title,
                        content,
                        imageUrl,
                        item.optString("notebook_name", ""),
                        item.optString("subject", ""),
                        item.optString("chapter", ""),
                        readKnowledgePoint(item),
                        readErrorTags(item),
                        normalizeDifficultyValue(item.optString("difficulty", "normal")),
                        readDifficultyLabel(item),
                        hasForgettingProbability,
                        hasForgettingProbability ? item.optDouble("forgetting_probability") : 0.0,
                        readOptionalInt(item, "review_count"),
                        mistakeCount,
                        recommendationReason,
                        recommendationReasons,
                        item.optBoolean("is_favorite", item.optBoolean("isFavorite", false))
                ));
            }
            return recommendations;
        }

        List<Mistake> getMistakes(
                int notebookId,
                String keyword,
                String sort,
                String minForgetting
        ) throws IOException, JSONException, ApiException {
            StringBuilder path = new StringBuilder("/api/notebooks/")
                    .append(notebookId)
                    .append("/mistakes");
            List<String> queryParts = new ArrayList<>();
            if (keyword != null && !keyword.trim().isEmpty()) {
                queryParts.add("keyword=" + encodeQuery(keyword.trim()));
            }
            if (sort != null && !sort.trim().isEmpty()) {
                queryParts.add("sort=" + encodeQuery(sort.trim()));
            }
            if (minForgetting != null && !minForgetting.trim().isEmpty()) {
                queryParts.add("min_forgetting=" + encodeQuery(minForgetting.trim()));
            }
            if (!queryParts.isEmpty()) {
                path.append("?");
                for (int index = 0; index < queryParts.size(); index++) {
                    if (index > 0) {
                        path.append("&");
                    }
                    path.append(queryParts.get(index));
                }
            }

            JSONObject response = request("GET", path.toString(), null);
            JSONArray data = response.getJSONArray("data");
            List<Mistake> mistakes = new ArrayList<>();
            for (int index = 0; index < data.length(); index++) {
                mistakes.add(parseMistakeSummary(data.getJSONObject(index)));
            }
            return mistakes;
        }

        private Mistake parseMistakeSummary(JSONObject item) {
            String title = item.optString("title", "");
            if (title.isEmpty()) {
                title = item.optString("question", "未命名错题");
            }

            String content = item.optString("content", "");
            if (content.isEmpty()) {
                content = item.optString("answer", "");
            }

            boolean hasForgettingProbability = hasValue(item, "forgetting_probability");
            int mistakeCount = readOptionalInt(item, "mistake_count");
            if (mistakeCount < 0) {
                mistakeCount = readOptionalInt(item, "error_count");
            }

            return new Mistake(
                    item.optInt("id", item.optInt("mistake_id")),
                    title,
                    content,
                    item.optString("subject", ""),
                    item.optString("chapter", ""),
                    readKnowledgePoint(item),
                    readErrorTags(item),
                    normalizeDifficultyValue(item.optString("difficulty", "normal")),
                    readDifficultyLabel(item),
                    hasForgettingProbability,
                    hasForgettingProbability ? item.optDouble("forgetting_probability") : 0.0,
                    readOptionalInt(item, "review_count"),
                    mistakeCount,
                    item.optBoolean("is_favorite", item.optBoolean("isFavorite", false))
            );
        }

        MistakeDetail getMistakeDetail(int mistakeId) throws IOException, JSONException, ApiException {
            JSONObject response = request("GET", "/api/mistakes/" + mistakeId, null);
            JSONObject data = response.getJSONObject("data");
            String title = data.optString("title", "");
            if (title.isEmpty()) {
                title = data.optString("question", "未命名错题");
            }

            String content = data.optString("content", "");
            if (content.isEmpty()) {
                content = data.optString("answer", "");
            }

            String imageUrl = normalizeImageReference(
                    data.optString("image_url", ""),
                    data.optString("image_path", "")
            );

            List<MistakeImage> images = new ArrayList<>();
            JSONArray imageArray = data.optJSONArray("images");
            if (imageArray != null) {
                for (int index = 0; index < imageArray.length(); index++) {
                    JSONObject imageItem = imageArray.optJSONObject(index);
                    if (imageItem == null) {
                        continue;
                    }
                    String itemUrl = normalizeImageReference(
                            imageItem.optString("image_url", ""),
                            imageItem.optString("image_path", "")
                    );
                    if (hasUsableImageReference(itemUrl)) {
                        images.add(new MistakeImage(imageItem.optInt("id"), itemUrl));
                    }
                }
            }
            if (images.isEmpty() && hasUsableImageReference(imageUrl)) {
                images.add(new MistakeImage(-1, imageUrl));
            }

            boolean hasForgettingProbability = hasValue(data, "forgetting_probability");
            int mistakeCount = readOptionalInt(data, "mistake_count");
            if (mistakeCount < 0) {
                mistakeCount = readOptionalInt(data, "error_count");
            }

            return new MistakeDetail(
                    data.optInt("id", mistakeId),
                    title,
                    content,
                    imageUrl,
                    images,
                    data.optString("subject", ""),
                    data.optString("chapter", ""),
                    readKnowledgePoint(data),
                    readErrorTags(data),
                    normalizeDifficultyValue(data.optString("difficulty", "normal")),
                    readDifficultyLabel(data),
                    hasForgettingProbability,
                    hasForgettingProbability ? data.optDouble("forgetting_probability") : 0.0,
                    readOptionalInt(data, "review_count"),
                    mistakeCount,
                    data.optString("created_at", ""),
                    data.optBoolean("is_favorite", data.optBoolean("isFavorite", false))
            );
        }

        AiAnalysis getAiAnalysis(int mistakeId) throws IOException, JSONException, ApiException {
            JSONObject response = request("GET", "/api/mistakes/" + mistakeId + "/ai-analysis", null);
            JSONObject data = response.getJSONObject("data");
            return new AiAnalysis(
                    data.optInt("mistake_id", mistakeId),
                    data.optString("analysis", ""),
                    readStringList(data, "possible_reasons"),
                    readStringList(data, "study_suggestions"),
                    data.optString("review_priority", "")
            );
        }

        Bitmap loadBitmap(String rawUrl) throws IOException {
            HttpURLConnection connection = (HttpURLConnection) new URL(normalizeAssetUrl(rawUrl)).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            String cookie = readSessionCookie();
            if (cookie != null && !cookie.isEmpty()) {
                connection.setRequestProperty("Cookie", cookie);
            }

            int statusCode = connection.getResponseCode();
            if (statusCode < 200 || statusCode >= 300) {
                connection.disconnect();
                return null;
            }

            try (InputStream stream = connection.getInputStream()) {
                return BitmapFactory.decodeStream(stream);
            } finally {
                connection.disconnect();
            }
        }

        private String normalizeAssetUrl(String rawUrl) {
            String value = rawUrl == null ? "" : rawUrl.trim();
            if (value.startsWith("http://") || value.startsWith("https://")) {
                return value;
            }
            if (value.startsWith("/")) {
                return API_BASE_URL + value;
            }
            return API_BASE_URL + "/" + value;
        }

        private String encodeQuery(String value) throws IOException {
            return URLEncoder.encode(value, "UTF-8");
        }

        private int readOptionalInt(JSONObject item, String key) {
            if (!hasValue(item, key)) {
                return -1;
            }
            return item.optInt(key, -1);
        }

        private boolean hasValue(JSONObject item, String key) {
            return item.has(key) && !item.isNull(key);
        }

        private List<String> readStringList(JSONObject item, String key) throws JSONException {
            List<String> values = new ArrayList<>();
            JSONArray array = item.optJSONArray(key);
            if (array == null) {
                return values;
            }
            for (int index = 0; index < array.length(); index++) {
                String value = array.optString(index, "").trim();
                if (!value.isEmpty()) {
                    values.add(value);
                }
            }
            return values;
        }

        private String joinText(List<String> values, String separator) {
            StringBuilder builder = new StringBuilder();
            for (String value : values) {
                if (value == null || value.trim().isEmpty()) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append(separator);
                }
                builder.append(value.trim());
            }
            return builder.toString();
        }

        private JSONObject request(String method, String path, JSONObject body)
                throws IOException, JSONException, ApiException {
            HttpURLConnection connection = (HttpURLConnection) new URL(API_BASE_URL + path).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Accept", "application/json");
            String cookie = readSessionCookie();
            if (cookie != null && !cookie.isEmpty()) {
                connection.setRequestProperty("Cookie", cookie);
            }

            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream outputStream = connection.getOutputStream();
                     BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                             outputStream,
                             StandardCharsets.UTF_8
                     ))) {
                    writer.write(body.toString());
                }
            }

            int statusCode = connection.getResponseCode();
            saveCookies(connection.getHeaderFields());

            String responseBody = readBody(
                    statusCode >= 200 && statusCode < 400
                            ? connection.getInputStream()
                            : connection.getErrorStream()
            );
            connection.disconnect();

            return parseResponse(statusCode, responseBody);
        }

        private JSONObject parseResponse(int statusCode, String responseBody)
                throws JSONException, ApiException {
            JSONObject response = responseBody.isEmpty() ? new JSONObject() : new JSONObject(responseBody);
            if (responseBody.isEmpty() && statusCode >= 200 && statusCode < 300) {
                response.put("success", true);
            }
            boolean success = response.optBoolean("success", false);
            if (!success) {
                String message = response.optString("message", "请求失败，请稍后重试");
                throw new ApiException(message);
            }
            return response;
        }

        private void writeUtf8(OutputStream outputStream, String value) throws IOException {
            outputStream.write(value.getBytes(StandardCharsets.UTF_8));
        }

        private String resolveImageMimeType(Uri uri) {
            String mimeType = appContext.getContentResolver().getType(uri);
            if (mimeType == null || !mimeType.startsWith("image/")) {
                return "image/jpeg";
            }
            return mimeType;
        }

        private String resolveImageFileName(Uri uri) {
            String fileName = readDisplayName(uri);
            if (fileName == null || fileName.trim().isEmpty()) {
                String lastSegment = uri.getLastPathSegment();
                fileName = lastSegment == null || lastSegment.trim().isEmpty()
                        ? "mistake_image"
                        : lastSegment;
            }

            fileName = escapeMultipartFileName(fileName.trim());
            if (fileName.indexOf('.') >= 0) {
                return fileName;
            }

            String extension = MimeTypeMap.getSingleton()
                    .getExtensionFromMimeType(resolveImageMimeType(uri));
            if (extension == null || extension.isEmpty()) {
                extension = "jpg";
            }
            return fileName + "." + extension;
        }

        private String readDisplayName(Uri uri) {
            try (Cursor cursor = appContext.getContentResolver().query(
                    uri,
                    new String[]{OpenableColumns.DISPLAY_NAME},
                    null,
                    null,
                    null
            )) {
                if (cursor != null && cursor.moveToFirst()) {
                    int nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameIndex >= 0) {
                        return cursor.getString(nameIndex);
                    }
                }
            } catch (Exception ignored) {
                return null;
            }
            return null;
        }

        private String escapeMultipartFileName(String fileName) {
            return fileName
                    .replace("/", "_")
                    .replace("\\", "_")
                    .replace("\"", "_")
                    .replace("\r", "_")
                    .replace("\n", "_");
        }

        private void saveCookies(Map<String, List<String>> headers) {
            List<String> setCookies = null;
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                String key = entry.getKey();
                if (key != null && "Set-Cookie".equalsIgnoreCase(key)) {
                    setCookies = entry.getValue();
                    break;
                }
            }
            if (setCookies == null || setCookies.isEmpty()) {
                return;
            }

            List<String> cookiePairs = new ArrayList<>();
            for (String setCookie : setCookies) {
                String[] parts = setCookie.split(";", 2);
                if (parts.length > 0 && !parts[0].trim().isEmpty()) {
                    cookiePairs.add(parts[0].trim());
                }
            }

            if (!cookiePairs.isEmpty()) {
                storeSessionCookie(joinCookies(cookiePairs));
            }
        }

        void logoutClearSession() {
            inMemoryCookie = "";
            preferences.edit().remove(PREF_COOKIE).apply();
        }

        private String readSessionCookie() {
            if (inMemoryCookie != null && !inMemoryCookie.isEmpty()) {
                return inMemoryCookie;
            }

            String storedCookie = preferences.getString(PREF_COOKIE, "");
            if (storedCookie == null || storedCookie.isEmpty()) {
                return "";
            }

            if (!storedCookie.contains(".")) {
                storeSessionCookie(storedCookie);
                return storedCookie;
            }

            try {
                return decryptCookie(storedCookie);
            } catch (GeneralSecurityException | IOException | IllegalArgumentException exception) {
                logoutClearSession();
                return "";
            }
        }

        private void storeSessionCookie(String cookie) {
            inMemoryCookie = cookie == null ? "" : cookie;
            if (inMemoryCookie.isEmpty()) {
                logoutClearSession();
                return;
            }

            try {
                preferences.edit().putString(PREF_COOKIE, encryptCookie(inMemoryCookie)).apply();
            } catch (GeneralSecurityException | IOException exception) {
                preferences.edit().remove(PREF_COOKIE).apply();
            }
        }

        private String encryptCookie(String cookie) throws GeneralSecurityException, IOException {
            Cipher cipher = Cipher.getInstance(COOKIE_CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, cookieSecretKey());
            byte[] encrypted = cipher.doFinal(cookie.getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP)
                    + "."
                    + Base64.encodeToString(encrypted, Base64.NO_WRAP);
        }

        private String decryptCookie(String value) throws GeneralSecurityException, IOException {
            String[] parts = value.split("\\.", 2);
            if (parts.length != 2) {
                throw new GeneralSecurityException("Invalid encrypted cookie");
            }

            byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
            byte[] encrypted = Base64.decode(parts[1], Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance(COOKIE_CIPHER);
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    cookieSecretKey(),
                    new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            );
            return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
        }

        private SecretKey cookieSecretKey() throws GeneralSecurityException, IOException {
            KeyStore keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER);
            keyStore.load(null);
            if (!keyStore.containsAlias(COOKIE_KEY_ALIAS)) {
                KeyGenerator keyGenerator = KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_AES,
                        KEYSTORE_PROVIDER
                );
                keyGenerator.init(
                        new KeyGenParameterSpec.Builder(
                                COOKIE_KEY_ALIAS,
                                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT
                        )
                                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                                .setRandomizedEncryptionRequired(true)
                                .build()
                );
                keyGenerator.generateKey();
            }

            KeyStore.Entry entry = keyStore.getEntry(COOKIE_KEY_ALIAS, null);
            if (!(entry instanceof KeyStore.SecretKeyEntry)) {
                throw new GeneralSecurityException("Invalid cookie key");
            }
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }

        private String joinCookies(List<String> cookiePairs) {
            StringBuilder builder = new StringBuilder();
            for (int index = 0; index < cookiePairs.size(); index++) {
                if (index > 0) {
                    builder.append("; ");
                }
                builder.append(cookiePairs.get(index));
            }
            return builder.toString();
        }

        private String readBody(InputStream stream) throws IOException {
            if (stream == null) {
                return "";
            }

            StringBuilder builder = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                    stream,
                    StandardCharsets.UTF_8
            ))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    builder.append(line);
                }
            }
            return builder.toString();
        }
    }
}
