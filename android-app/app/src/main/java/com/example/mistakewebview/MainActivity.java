package com.example.mistakewebview;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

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
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends ComponentActivity {
    private static final String API_BASE_URL = "https://ml-project-v54g.onrender.com";
    private static final int REQUEST_PICK_IMAGE = 1001;
    private static final int BLUE = Color.rgb(47, 107, 255);
    private static final int TEXT_PRIMARY = Color.rgb(31, 41, 55);
    private static final int TEXT_SECONDARY = Color.rgb(107, 114, 128);
    private static final int SURFACE = Color.rgb(248, 250, 252);

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private ApiClient apiClient;
    private boolean showingMistakeList;
    private boolean showingMistakeDetail;
    private boolean showingAddMistake;
    private boolean showingEditMistake;
    private boolean showingReviewRecommendations;
    private boolean showingReminderSettings;
    private boolean showingRegister;
    private boolean returnToReviewRecommendations;
    private boolean pendingOpenReviewRecommendations;
    private Notebook currentNotebook;
    private int currentMistakeId = -1;
    private int pendingImageUploadMistakeId = -1;
    private TextView pendingImageUploadStatus;
    private Button pendingImageUploadButton;
    private String pendingImageUploadButtonText = "上传图片";
    private Uri pendingCameraImageUri;
    private File pendingCameraImageFile;
    private ActivityResultLauncher<Uri> takePictureLauncher;
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        takePictureLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicture(),
                this::handleCameraResult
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
        if (requestCode != REQUEST_PICK_IMAGE) {
            return;
        }

        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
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

        uploadSelectedImage(mistakeId, data.getData());
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (showingEditMistake) {
            if (currentMistakeId > 0) {
                showMistakeDetailPage(currentMistakeId, returnToReviewRecommendations);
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
            if (currentNotebook != null) {
                showMistakeListPage(currentNotebook);
            } else {
                showNotebookListPage();
            }
            return;
        }
        if (showingMistakeDetail) {
            if (returnToReviewRecommendations) {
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
            showNotebookListPage();
            return;
        }
        if (showingReminderSettings) {
            showNotebookListPage();
            return;
        }
        if (showingRegister) {
            showLoginPage();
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
            showNotebookListPage();
        }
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

        ProgressBar progressBar = new ProgressBar(this);
        root.addView(progressBar);

        TextView message = text("正在检查登录状态...", 16, TEXT_SECONDARY);
        message.setGravity(Gravity.CENTER);
        root.addView(message, marginParams(-1, -2, 0, dp(16), 0, 0));

        setContentView(root);
    }

    private void showLoginPage() {
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = null;
        currentMistakeId = -1;
        LinearLayout root = baseRoot();
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(56), dp(24), dp(24));

        TextView title = text("错题管理", 28, TEXT_PRIMARY);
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
        loginButton.setTextSize(16);
        loginButton.setTextColor(Color.WHITE);
        loginButton.setBackgroundColor(BLUE);
        root.addView(loginButton, marginParams(-1, dp(52), 0, 0, 0, dp(12)));

        Button registerEntryButton = new Button(this);
        registerEntryButton.setText("没有账号？注册");
        registerEntryButton.setTextSize(15);
        registerEntryButton.setOnClickListener(view -> showRegisterPage());
        root.addView(registerEntryButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        ProgressBar progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, marginParams(-2, -2, 0, dp(4), 0, dp(8)));

        TextView errorText = text("", 14, Color.rgb(185, 28, 28));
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
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingRegister = true;
        returnToReviewRecommendations = false;
        currentNotebook = null;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(44), dp(24), dp(24));

        TextView title = text("注册账号", 28, TEXT_PRIMARY);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView subtitle = text("注册后自动登录并进入错题本", 15, TEXT_SECONDARY);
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
        registerButton.setTextSize(16);
        registerButton.setTextColor(Color.WHITE);
        registerButton.setBackgroundColor(BLUE);
        root.addView(registerButton, marginParams(-1, dp(52), 0, 0, 0, dp(12)));

        Button backLoginButton = new Button(this);
        backLoginButton.setText("返回登录");
        backLoginButton.setTextSize(15);
        backLoginButton.setOnClickListener(view -> showLoginPage());
        root.addView(backLoginButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        ProgressBar progressBar = new ProgressBar(this);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, marginParams(-2, -2, 0, dp(4), 0, dp(8)));

        TextView errorText = text("", 14, Color.rgb(185, 28, 28));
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
                        errorText.setTextColor(Color.rgb(185, 28, 28));
                        errorText.setText(readableMessage(exception));
                    });
                }
            });
        });

        setContentView(root);
    }

    private void showNotebookListPage() {
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = null;
        currentMistakeId = -1;
        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        TextView title = text("我的错题本", 26, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        Button reviewButton = new Button(this);
        reviewButton.setText("今日推荐复习");
        reviewButton.setTextSize(16);
        reviewButton.setTextColor(Color.WHITE);
        reviewButton.setBackgroundColor(BLUE);
        reviewButton.setOnClickListener(view -> showReviewRecommendationsPage());
        root.addView(reviewButton, marginParams(-1, dp(48), 0, dp(12), 0, dp(12)));

        Button reminderButton = new Button(this);
        reminderButton.setText("复习提醒设置");
        reminderButton.setTextSize(16);
        reminderButton.setTextColor(Color.WHITE);
        reminderButton.setBackgroundColor(BLUE);
        reminderButton.setOnClickListener(view -> showReminderSettingsPage());
        root.addView(reminderButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        TextView status = text("正在加载错题本...", 15, TEXT_SECONDARY);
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
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        Button createNotebookButton = new Button(this);
        createNotebookButton.setText("新建错题本");
        createNotebookButton.setTextSize(16);
        createNotebookButton.setTextColor(Color.WHITE);
        createNotebookButton.setBackgroundColor(BLUE);
        createNotebookButton.setOnClickListener(view -> showNotebookNameDialog(
                "新建错题本",
                "",
                this::createNotebook
        ));
        root.addView(createNotebookButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        View.OnClickListener loadAction = view -> loadNotebooks(status, listContainer, retryButton);
        retryButton.setOnClickListener(loadAction);
        setContentView(root);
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
                    status.setTextColor(Color.rgb(185, 28, 28));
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
            status.setText("暂无错题本");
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
        row.setBackgroundColor(Color.WHITE);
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
        editButton.setTextSize(14);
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
        deleteButton.setTextSize(14);
        deleteButton.setTextColor(Color.WHITE);
        deleteButton.setBackgroundColor(Color.rgb(220, 38, 38));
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

    private void showReviewRecommendationsPage() {
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = true;
        showingReminderSettings = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = null;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText("返回错题本");
        backButton.setOnClickListener(view -> showNotebookListPage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = text("今日推荐复习", 26, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView status = text("正在加载推荐复习...", 15, TEXT_SECONDARY);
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
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));
        retryButton.setOnClickListener(view -> loadReviewRecommendations(status, listContainer, retryButton));

        setContentView(root);
        loadReviewRecommendations(status, listContainer, retryButton);
    }

    private void showReminderSettingsPage() {
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = true;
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
        backButton.setText("返回错题本");
        backButton.setOnClickListener(view -> showNotebookListPage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = text("复习提醒设置", 26, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView status = text(reminderStatusText(enabled, savedHour, savedMinute), 15, TEXT_SECONDARY);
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
        saveButton.setTextSize(16);
        saveButton.setTextColor(Color.WHITE);
        saveButton.setBackgroundColor(BLUE);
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

        setContentView(root);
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
                    status.setTextColor(Color.rgb(185, 28, 28));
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

    private View reviewRecommendationRow(ReviewRecommendation recommendation) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        row.setBackgroundColor(Color.WHITE);
        row.setClickable(true);
        row.setOnClickListener(view -> showMistakeDetailPage(recommendation.id, true));

        TextView title = text(
                recommendation.title.isEmpty() ? "未命名错题" : recommendation.title,
                18,
                TEXT_PRIMARY
        );
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(title, matchWrap());

        TextView preview = text(previewText(recommendation.content), 14, TEXT_SECONDARY);
        row.addView(preview, marginParams(-1, -2, 0, dp(6), 0, dp(8)));

        if (!recommendation.notebookName.isEmpty()) {
            TextView notebookName = text("错题本：" + recommendation.notebookName, 13, TEXT_SECONDARY);
            row.addView(notebookName, marginParams(-1, -2, 0, 0, 0, dp(6)));
        }

        TextView meta = text(recommendationMeta(recommendation), 13, TEXT_SECONDARY);
        row.addView(meta, matchWrap());
        return row;
    }

    private void showMistakeListPage(Notebook notebook) {
        showingMistakeList = true;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = notebook;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText("返回错题本");
        backButton.setOnClickListener(view -> showNotebookListPage());
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = text("错题列表 - " + displayNotebookName(notebook), 24, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView status = text("正在加载错题...", 15, TEXT_SECONDARY);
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
        addButton.setTextSize(16);
        addButton.setTextColor(Color.WHITE);
        addButton.setBackgroundColor(BLUE);
        addButton.setOnClickListener(view -> showAddMistakePage(notebook));
        root.addView(addButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));

        Button retryButton = new Button(this);
        retryButton.setText("重新加载");
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));
        retryButton.setOnClickListener(view -> loadMistakes(notebook, status, listContainer, retryButton));

        setContentView(root);
        loadMistakes(notebook, status, listContainer, retryButton);
    }

    private void loadMistakes(
            Notebook notebook,
            TextView status,
            LinearLayout listContainer,
            Button retryButton
    ) {
        status.setText("正在加载错题...");
        status.setTextColor(TEXT_SECONDARY);
        retryButton.setVisibility(View.GONE);
        listContainer.removeAllViews();

        executor.execute(() -> {
            try {
                List<Mistake> mistakes = apiClient.getMistakes(notebook.id);
                runOnMain(() -> renderMistakes(mistakes, status, listContainer, retryButton));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(Color.rgb(185, 28, 28));
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void renderMistakes(
            List<Mistake> mistakes,
            TextView status,
            LinearLayout listContainer,
            Button retryButton
    ) {
        retryButton.setVisibility(View.GONE);
        listContainer.removeAllViews();

        if (mistakes.isEmpty()) {
            status.setText("暂无错题");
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
        row.setBackgroundColor(Color.WHITE);
        row.setClickable(true);
        row.setOnClickListener(view -> showMistakeDetailPage(mistake.id));

        TextView title = text(mistake.title.isEmpty() ? "未命名错题" : mistake.title, 18, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        row.addView(title, matchWrap());

        TextView preview = text(previewText(mistake.content), 14, TEXT_SECONDARY);
        row.addView(preview, marginParams(-1, -2, 0, dp(6), 0, dp(8)));

        TextView meta = text(mistakeMeta(mistake), 13, TEXT_SECONDARY);
        row.addView(meta, matchWrap());
        return row;
    }

    private void showAddMistakePage(Notebook notebook) {
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = true;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingRegister = false;
        returnToReviewRecommendations = false;
        currentNotebook = notebook;
        currentMistakeId = -1;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText("返回错题列表");
        backButton.setOnClickListener(view -> showMistakeListPage(notebook));
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = text("添加错题", 26, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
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
        form.addView(titleInput, marginParams(-1, dp(96), 0, 0, 0, dp(12)));

        EditText contentInput = input("解析/答案（可选）", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        contentInput.setMinLines(5);
        contentInput.setGravity(Gravity.TOP | Gravity.START);
        form.addView(contentInput, marginParams(-1, dp(160), 0, 0, 0, dp(12)));

        TextView messageText = text("", 14, Color.rgb(185, 28, 28));
        form.addView(messageText, matchWrap());

        Button saveButton = new Button(this);
        saveButton.setText("保存");
        saveButton.setTextSize(16);
        saveButton.setTextColor(Color.WHITE);
        saveButton.setBackgroundColor(BLUE);
        root.addView(saveButton, marginParams(-1, dp(52), 0, dp(12), 0, 0));

        saveButton.setOnClickListener(view -> {
            String mistakeTitle = titleInput.getText().toString().trim();
            String content = contentInput.getText().toString().trim();

            if (mistakeTitle.isEmpty()) {
                messageText.setText("题目不能为空");
                return;
            }

            saveButton.setEnabled(false);
            titleInput.setEnabled(false);
            contentInput.setEnabled(false);
            messageText.setTextColor(TEXT_SECONDARY);
            messageText.setText("保存中...");

            executor.execute(() -> {
                try {
                    apiClient.createMistake(notebook.id, mistakeTitle, content);
                    runOnMain(() -> {
                        Toast.makeText(this, "添加成功", Toast.LENGTH_SHORT).show();
                        showMistakeListPage(notebook);
                    });
                } catch (ApiException | IOException | JSONException exception) {
                    runOnMain(() -> {
                        saveButton.setEnabled(true);
                        titleInput.setEnabled(true);
                        contentInput.setEnabled(true);
                        messageText.setTextColor(Color.rgb(185, 28, 28));
                        messageText.setText(readableMessage(exception));
                    });
                }
            });
        });

        setContentView(root);
    }

    private void showMistakeDetailPage(int mistakeId) {
        showMistakeDetailPage(mistakeId, false);
    }

    private void showMistakeDetailPage(int mistakeId, boolean fromReviewRecommendations) {
        showingMistakeList = false;
        showingMistakeDetail = true;
        showingAddMistake = false;
        showingEditMistake = false;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingRegister = false;
        returnToReviewRecommendations = fromReviewRecommendations;
        currentMistakeId = mistakeId;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText(fromReviewRecommendations ? "返回推荐复习" : "返回错题列表");
        backButton.setOnClickListener(view -> {
            if (returnToReviewRecommendations) {
                showReviewRecommendationsPage();
            } else if (currentNotebook != null) {
                showMistakeListPage(currentNotebook);
            } else {
                showNotebookListPage();
            }
        });
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = text("错题详情", 26, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView status = text("正在加载错题详情...", 15, TEXT_SECONDARY);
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
        retryButton.setVisibility(View.GONE);
        root.addView(retryButton, marginParams(-1, dp(48), 0, dp(12), 0, 0));
        retryButton.setOnClickListener(view -> loadMistakeDetail(mistakeId, status, detailContainer, retryButton));

        setContentView(root);
        loadMistakeDetail(mistakeId, status, detailContainer, retryButton);
    }

    private void loadMistakeDetail(
            int mistakeId,
            TextView status,
            LinearLayout detailContainer,
            Button retryButton
    ) {
        status.setText("正在加载错题详情...");
        status.setTextColor(TEXT_SECONDARY);
        retryButton.setVisibility(View.GONE);
        detailContainer.removeAllViews();

        executor.execute(() -> {
            try {
                MistakeDetail detail = apiClient.getMistakeDetail(mistakeId);
                runOnMain(() -> renderMistakeDetail(detail, status, detailContainer, retryButton));
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    status.setText(readableMessage(exception));
                    status.setTextColor(Color.rgb(185, 28, 28));
                    retryButton.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    private void renderMistakeDetail(
            MistakeDetail detail,
            TextView status,
            LinearLayout detailContainer,
            Button retryButton
    ) {
        retryButton.setVisibility(View.GONE);
        detailContainer.removeAllViews();
        status.setText("加载完成");
        status.setTextColor(TEXT_SECONDARY);

        Button editButton = new Button(this);
        editButton.setText("编辑");
        editButton.setTextSize(16);
        editButton.setTextColor(Color.WHITE);
        editButton.setBackgroundColor(BLUE);
        editButton.setOnClickListener(view -> showEditMistakePage(detail));
        detailContainer.addView(editButton, marginParams(-1, dp(48), 0, 0, 0, dp(10)));

        Button deleteButton = new Button(this);
        deleteButton.setText("删除");
        deleteButton.setTextSize(16);
        deleteButton.setTextColor(Color.WHITE);
        deleteButton.setBackgroundColor(Color.rgb(220, 38, 38));
        deleteButton.setOnClickListener(view -> confirmDeleteMistake(detail.id, status, deleteButton));
        detailContainer.addView(deleteButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        Button uploadImageButton = new Button(this);
        uploadImageButton.setText("上传图片");
        uploadImageButton.setTextSize(16);
        uploadImageButton.setTextColor(Color.WHITE);
        uploadImageButton.setBackgroundColor(BLUE);
        uploadImageButton.setOnClickListener(view -> openImagePicker(detail.id, status, uploadImageButton));
        detailContainer.addView(uploadImageButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        Button cameraUploadButton = new Button(this);
        cameraUploadButton.setText("拍照上传");
        cameraUploadButton.setTextSize(16);
        cameraUploadButton.setTextColor(Color.WHITE);
        cameraUploadButton.setBackgroundColor(BLUE);
        cameraUploadButton.setOnClickListener(view -> openCameraForUpload(detail.id, status, cameraUploadButton));
        detailContainer.addView(cameraUploadButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        Button rememberedButton = new Button(this);
        rememberedButton.setText("已掌握");
        rememberedButton.setTextSize(16);
        rememberedButton.setTextColor(Color.WHITE);
        rememberedButton.setBackgroundColor(Color.rgb(22, 163, 74));

        Button forgotButton = new Button(this);
        forgotButton.setText("仍然不会");
        forgotButton.setTextSize(16);
        forgotButton.setTextColor(Color.WHITE);
        forgotButton.setBackgroundColor(Color.rgb(234, 88, 12));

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
        detailContainer.addView(rememberedButton, marginParams(-1, dp(48), 0, 0, 0, dp(10)));
        detailContainer.addView(forgotButton, marginParams(-1, dp(48), 0, 0, 0, dp(12)));

        detailContainer.addView(sectionBlock("题目", detail.title.isEmpty() ? "未命名错题" : detail.title));
        detailContainer.addView(sectionBlock("内容/解析", detail.content.isEmpty() ? "暂无内容" : detail.content));
        detailContainer.addView(sectionBlock("复习信息", detailMeta(detail)));
        detailContainer.addView(sectionBlock("创建时间", detail.createdAt.isEmpty() ? "暂无创建时间" : detail.createdAt));

        if (detail.imageUrl.isEmpty()) {
            detailContainer.addView(sectionBlock("图片", "暂无图片"));
        } else {
            LinearLayout imageBlock = new LinearLayout(this);
            imageBlock.setOrientation(LinearLayout.VERTICAL);
            imageBlock.setPadding(dp(16), dp(14), dp(16), dp(14));
            imageBlock.setBackgroundColor(Color.WHITE);

            TextView imageTitle = text("图片", 14, TEXT_SECONDARY);
            imageBlock.addView(imageTitle, matchWrap());

            TextView imageStatus = text("正在加载图片...", 14, TEXT_SECONDARY);
            imageBlock.addView(imageStatus, marginParams(-1, -2, 0, dp(8), 0, dp(8)));

            ImageView imageView = new ImageView(this);
            imageView.setAdjustViewBounds(true);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            imageView.setVisibility(View.GONE);
            imageBlock.addView(imageView, marginParams(-1, -2, 0, 0, 0, 0));

            detailContainer.addView(imageBlock, marginParams(-1, -2, 0, 0, 0, dp(10)));
            loadDetailImage(detail.imageUrl, imageView, imageStatus);
        }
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

        try {
            startActivityForResult(Intent.createChooser(intent, "选择图片"), REQUEST_PICK_IMAGE);
        } catch (Exception exception) {
            pendingImageUploadMistakeId = -1;
            clearPendingImageUploadViews();
            status.setTextColor(Color.rgb(185, 28, 28));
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
            status.setTextColor(Color.rgb(185, 28, 28));
            status.setText("无法打开相机");
        }
    }

    private void handleCameraResult(Boolean success) {
        int mistakeId = pendingImageUploadMistakeId;
        Uri imageUri = pendingCameraImageUri;
        pendingImageUploadMistakeId = -1;
        pendingCameraImageUri = null;

        if (!Boolean.TRUE.equals(success)) {
            deletePendingCameraFile();
            clearPendingImageUploadViews();
            return;
        }

        if (mistakeId <= 0 || imageUri == null) {
            deletePendingCameraFile();
            clearPendingImageUploadViews();
            Toast.makeText(this, "无法识别当前错题", Toast.LENGTH_SHORT).show();
            return;
        }

        uploadSelectedImage(mistakeId, imageUri);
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
        TextView status = pendingImageUploadStatus;
        Button uploadButton = pendingImageUploadButton;
        if (status != null) {
            status.setTextColor(TEXT_SECONDARY);
            status.setText("上传中...");
        }
        if (uploadButton != null) {
            uploadButton.setEnabled(false);
            uploadButton.setText("上传中...");
        }

        executor.execute(() -> {
            try {
                apiClient.uploadMistakeImage(mistakeId, imageUri);
                runOnMain(() -> {
                    Toast.makeText(this, "上传成功", Toast.LENGTH_SHORT).show();
                    deletePendingCameraFile();
                    clearPendingImageUploadViews();
                    showMistakeDetailPage(mistakeId, returnToReviewRecommendations);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    deletePendingCameraFile();
                    if (uploadButton != null) {
                        uploadButton.setEnabled(true);
                        uploadButton.setText(pendingImageUploadButtonText);
                    }
                    if (status != null) {
                        status.setTextColor(Color.rgb(185, 28, 28));
                        status.setText(readableMessage(exception));
                    } else {
                        Toast.makeText(this, readableMessage(exception), Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void clearPendingImageUploadViews() {
        pendingImageUploadStatus = null;
        pendingImageUploadButton = null;
        pendingImageUploadButtonText = "上传图片";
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
                    showMistakeDetailPage(mistakeId, returnToReviewRecommendations);
                });
            } catch (ApiException | IOException | JSONException exception) {
                runOnMain(() -> {
                    rememberedButton.setEnabled(true);
                    forgotButton.setEnabled(true);
                    rememberedButton.setText(originalRememberedText);
                    forgotButton.setText(originalForgotText);
                    status.setTextColor(Color.rgb(185, 28, 28));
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
                    if (currentNotebook != null) {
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
                    status.setTextColor(Color.rgb(185, 28, 28));
                    status.setText(readableMessage(exception));
                });
            }
        });
    }

    private void showEditMistakePage(MistakeDetail detail) {
        showingMistakeList = false;
        showingMistakeDetail = false;
        showingAddMistake = false;
        showingEditMistake = true;
        showingReviewRecommendations = false;
        showingReminderSettings = false;
        showingRegister = false;
        currentMistakeId = detail.id;

        LinearLayout root = baseRoot();
        root.setPadding(dp(20), dp(28), dp(20), dp(20));

        Button backButton = new Button(this);
        backButton.setText("返回错题详情");
        backButton.setOnClickListener(view -> showMistakeDetailPage(detail.id, returnToReviewRecommendations));
        root.addView(backButton, marginParams(-1, dp(44), 0, 0, 0, dp(12)));

        TextView title = text("编辑错题", 26, TEXT_PRIMARY);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, matchWrap());

        TextView status = text("", 14, Color.rgb(185, 28, 28));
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

        Button saveButton = new Button(this);
        saveButton.setText("保存");
        saveButton.setTextSize(16);
        saveButton.setTextColor(Color.WHITE);
        saveButton.setBackgroundColor(BLUE);
        root.addView(saveButton, marginParams(-1, dp(52), 0, dp(12), 0, 0));

        saveButton.setOnClickListener(view -> {
            String mistakeTitle = titleInput.getText().toString().trim();
            String content = contentInput.getText().toString().trim();

            if (mistakeTitle.isEmpty()) {
                status.setTextColor(Color.rgb(185, 28, 28));
                status.setText("题目不能为空");
                return;
            }

            saveButton.setEnabled(false);
            saveButton.setText("保存中...");
            titleInput.setEnabled(false);
            contentInput.setEnabled(false);
            status.setTextColor(TEXT_SECONDARY);
            status.setText("保存中...");

            executor.execute(() -> {
                try {
                    apiClient.updateMistake(detail.id, mistakeTitle, content);
                    runOnMain(() -> {
                        Toast.makeText(this, "保存成功", Toast.LENGTH_SHORT).show();
                        showMistakeDetailPage(detail.id, returnToReviewRecommendations);
                    });
                } catch (ApiException | IOException | JSONException exception) {
                    runOnMain(() -> {
                        saveButton.setEnabled(true);
                        saveButton.setText("保存");
                        titleInput.setEnabled(true);
                        contentInput.setEnabled(true);
                        status.setTextColor(Color.rgb(185, 28, 28));
                        status.setText(readableMessage(exception));
                    });
                }
            });
        });

        setContentView(root);
    }

    private void loadDetailImage(String imageUrl, ImageView imageView, TextView imageStatus) {
        executor.execute(() -> {
            try {
                Bitmap bitmap = apiClient.loadBitmap(imageUrl);
                runOnMain(() -> {
                    if (bitmap == null) {
                        imageStatus.setText("图片加载失败");
                        imageStatus.setTextColor(Color.rgb(185, 28, 28));
                        return;
                    }
                    imageStatus.setVisibility(View.GONE);
                    imageView.setImageBitmap(bitmap);
                    imageView.setVisibility(View.VISIBLE);
                });
            } catch (IOException exception) {
                runOnMain(() -> {
                    imageStatus.setText("图片加载失败");
                    imageStatus.setTextColor(Color.rgb(185, 28, 28));
                });
            }
        });
    }

    private View sectionBlock(String label, String value) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setPadding(dp(16), dp(14), dp(16), dp(14));
        block.setBackgroundColor(Color.WHITE);

        TextView labelView = text(label, 14, TEXT_SECONDARY);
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
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(SURFACE);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        return root;
    }

    private EditText input(String hint, int inputType) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setTextSize(16);
        editText.setInputType(inputType);
        editText.setPadding(dp(14), 0, dp(14), 0);
        editText.setBackgroundColor(Color.WHITE);
        return editText;
    }

    private TextView text(String value, int sp, int color) {
        TextView textView = new TextView(this);
        textView.setText(value);
        textView.setTextSize(sp);
        textView.setTextColor(color);
        return textView;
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

    private static class Mistake {
        final int id;
        final String title;
        final String content;
        final boolean hasForgettingProbability;
        final double forgettingProbability;
        final int reviewCount;
        final int mistakeCount;

        Mistake(
                int id,
                String title,
                String content,
                boolean hasForgettingProbability,
                double forgettingProbability,
                int reviewCount,
                int mistakeCount
        ) {
            this.id = id;
            this.title = title;
            this.content = content;
            this.hasForgettingProbability = hasForgettingProbability;
            this.forgettingProbability = forgettingProbability;
            this.reviewCount = reviewCount;
            this.mistakeCount = mistakeCount;
        }
    }

    private static class ReviewRecommendation {
        final int id;
        final String title;
        final String content;
        final String notebookName;
        final boolean hasForgettingProbability;
        final double forgettingProbability;
        final int reviewCount;
        final int mistakeCount;

        ReviewRecommendation(
                int id,
                String title,
                String content,
                String notebookName,
                boolean hasForgettingProbability,
                double forgettingProbability,
                int reviewCount,
                int mistakeCount
        ) {
            this.id = id;
            this.title = title;
            this.content = content;
            this.notebookName = notebookName;
            this.hasForgettingProbability = hasForgettingProbability;
            this.forgettingProbability = forgettingProbability;
            this.reviewCount = reviewCount;
            this.mistakeCount = mistakeCount;
        }
    }

    private static class MistakeDetail {
        final int id;
        final String title;
        final String content;
        final String imageUrl;
        final boolean hasForgettingProbability;
        final double forgettingProbability;
        final int reviewCount;
        final int mistakeCount;
        final String createdAt;

        MistakeDetail(
                int id,
                String title,
                String content,
                String imageUrl,
                boolean hasForgettingProbability,
                double forgettingProbability,
                int reviewCount,
                int mistakeCount,
                String createdAt
        ) {
            this.id = id;
            this.title = title;
            this.content = content;
            this.imageUrl = imageUrl;
            this.hasForgettingProbability = hasForgettingProbability;
            this.forgettingProbability = forgettingProbability;
            this.reviewCount = reviewCount;
            this.mistakeCount = mistakeCount;
            this.createdAt = createdAt;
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

        private final Context appContext;
        private final SharedPreferences preferences;

        ApiClient(Context context) {
            appContext = context.getApplicationContext();
            preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        }

        void getMe() throws IOException, JSONException, ApiException {
            request("GET", "/api/me", null);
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

        void createMistake(int notebookId, String title, String content)
                throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("title", title);
            body.put("content", content);
            request("POST", "/api/notebooks/" + notebookId + "/mistakes", body);
        }

        void updateMistake(int mistakeId, String title, String content)
                throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("title", title);
            body.put("content", content);
            request("PUT", "/api/mistakes/" + mistakeId, body);
        }

        void deleteMistake(int mistakeId) throws IOException, JSONException, ApiException {
            request("DELETE", "/api/mistakes/" + mistakeId, null);
        }

        void recordReviewFeedback(int mistakeId, String result)
                throws IOException, JSONException, ApiException {
            JSONObject body = new JSONObject();
            body.put("result", result);
            request("POST", "/api/mistakes/" + mistakeId + "/review", body);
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

            String cookie = preferences.getString(PREF_COOKIE, "");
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

                int mistakeId = item.optInt("id", item.optInt("mistake_id"));
                boolean hasForgettingProbability = hasValue(item, "forgetting_probability");
                int mistakeCount = readOptionalInt(item, "mistake_count");
                if (mistakeCount < 0) {
                    mistakeCount = readOptionalInt(item, "error_count");
                }

                recommendations.add(new ReviewRecommendation(
                        mistakeId,
                        title,
                        content,
                        item.optString("notebook_name", ""),
                        hasForgettingProbability,
                        hasForgettingProbability ? item.optDouble("forgetting_probability") : 0.0,
                        readOptionalInt(item, "review_count"),
                        mistakeCount
                ));
            }
            return recommendations;
        }

        List<Mistake> getMistakes(int notebookId) throws IOException, JSONException, ApiException {
            JSONObject response = request("GET", "/api/notebooks/" + notebookId + "/mistakes", null);
            JSONArray data = response.getJSONArray("data");
            List<Mistake> mistakes = new ArrayList<>();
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

                boolean hasForgettingProbability = hasValue(item, "forgetting_probability");
                int mistakeCount = readOptionalInt(item, "mistake_count");
                if (mistakeCount < 0) {
                    mistakeCount = readOptionalInt(item, "error_count");
                }

                mistakes.add(new Mistake(
                        item.optInt("id"),
                        title,
                        content,
                        hasForgettingProbability,
                        hasForgettingProbability ? item.optDouble("forgetting_probability") : 0.0,
                        readOptionalInt(item, "review_count"),
                        mistakeCount
                ));
            }
            return mistakes;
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

            String imageUrl = data.optString("image_url", "");
            if (imageUrl.isEmpty()) {
                String imagePath = data.optString("image_path", "");
                if (!imagePath.isEmpty()) {
                    imageUrl = imagePath.startsWith("/") || imagePath.startsWith("http")
                            ? imagePath
                            : "/static/" + imagePath;
                }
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
                    hasForgettingProbability,
                    hasForgettingProbability ? data.optDouble("forgetting_probability") : 0.0,
                    readOptionalInt(data, "review_count"),
                    mistakeCount,
                    data.optString("created_at", "")
            );
        }

        Bitmap loadBitmap(String rawUrl) throws IOException {
            HttpURLConnection connection = (HttpURLConnection) new URL(normalizeAssetUrl(rawUrl)).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            String cookie = preferences.getString(PREF_COOKIE, "");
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

        private int readOptionalInt(JSONObject item, String key) {
            if (!hasValue(item, key)) {
                return -1;
            }
            return item.optInt(key, -1);
        }

        private boolean hasValue(JSONObject item, String key) {
            return item.has(key) && !item.isNull(key);
        }

        private JSONObject request(String method, String path, JSONObject body)
                throws IOException, JSONException, ApiException {
            HttpURLConnection connection = (HttpURLConnection) new URL(API_BASE_URL + path).openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Accept", "application/json");
            String cookie = preferences.getString(PREF_COOKIE, "");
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
                preferences.edit().putString(PREF_COOKIE, joinCookies(cookiePairs)).apply();
            }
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
