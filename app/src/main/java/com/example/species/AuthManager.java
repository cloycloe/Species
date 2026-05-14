package com.example.species;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.HashMap;
import java.util.Map;

public class AuthManager {
    private static final String USERS_COLLECTION = "users";
    /**
     * Reserved admin credentials.
     *
     * Firebase Email/Password auth requires a valid email format, but the UI can still
     * accept "admin" as a username by mapping it to this canonical email internally.
     *
     * IMPORTANT: You must create this Firebase Auth user once:
     * email = ADMIN_CANONICAL_EMAIL, password = ADMIN_PASSWORD
     */
    public static final String ADMIN_USERNAME = "admin";
    /** What the user types in the app. */
    public static final String ADMIN_PASSWORD = "admin";
    public static final String ADMIN_CANONICAL_EMAIL = "admin@hamitrekscan.local";
    /** The real Firebase password (min 6 chars). */
    public static final String ADMIN_CANONICAL_PASSWORD = "admin@2026";
    public static final String ADMIN_DISPLAY_NAME = "Admin";

    public interface AuthCallback {
        void onSuccess(User user);

        void onError(String message);
    }

    public interface RegistrationCallback {
        void onSuccess(String role);

        void onError(String message);
    }

    private final Context context;
    private final DatabaseHelper databaseHelper;
    private final SessionManager sessionManager;

    public AuthManager(Context context) {
        this.context = context.getApplicationContext();
        this.databaseHelper = new DatabaseHelper(this.context);
        this.sessionManager = new SessionManager(this.context);
    }

    public void signIn(String email, String password, AuthCallback callback) {
        // Online-only auth
        if (!NetworkAvailability.isOnline(context)) {
            callback.onError("Internet connection is required to sign in.");
            return;
        }
        if (!FirebaseAvailability.isConfigured(context)) {
            callback.onError("Firebase is not configured on this build.");
            return;
        }

        String normalizedEmail = normalizeEmailInput(email);
        String normalizedPassword = normalizePasswordInput(email, password);
        FirebaseAuth.getInstance()
                    .signInWithEmailAndPassword(normalizedEmail, normalizedPassword)
                    .addOnSuccessListener(result -> {
                        FirebaseUser firebaseUser = result.getUser();
                        if (firebaseUser == null) {
                            callback.onError("Unable to complete sign in right now.");
                            return;
                        }
                        fetchFirebaseUserProfile(firebaseUser, normalizedPassword, callback);
                    })
                    .addOnFailureListener(e -> {
                        callback.onError(
                                e.getLocalizedMessage() != null
                                        ? e.getLocalizedMessage()
                                        : "Unable to sign in right now."
                        );
                    });
    }

    public void refreshActiveSession(AuthCallback callback) {
        if (FirebaseAvailability.isConfigured(context)) {
            FirebaseUser firebaseUser = FirebaseAuth.getInstance().getCurrentUser();
            if (firebaseUser != null) {
                fetchFirebaseUserProfile(firebaseUser, null, callback);
                return;
            }
        }

        if (sessionManager.hasActiveSession()) {
            callback.onSuccess(new User(
                    0,
                    sessionManager.getFullName(),
                    sessionManager.getEmail(),
                    "",
                    String.valueOf(System.currentTimeMillis()),
                    sessionManager.getRole()
            ));
        } else {
            callback.onError("No active session found.");
        }
    }

    public void signUp(String fullName, String email, String password, RegistrationCallback callback) {
        // Online-only registration
        if (!NetworkAvailability.isOnline(context)) {
            callback.onError("Internet connection is required to sign up.");
            return;
        }
        if (!FirebaseAvailability.isConfigured(context)) {
            callback.onError("Firebase is not configured on this build.");
            return;
        }

        // Protect reserved admin account alias/canonical email.
        String normalizedEmail = normalizeEmailInput(email);
        if (isReservedAdminEmailOrAlias(email) || ADMIN_CANONICAL_EMAIL.equalsIgnoreCase(normalizedEmail)) {
            callback.onError("This username/email is reserved for the admin account.");
            return;
        }

        FirebaseAuth.getInstance()
                .createUserWithEmailAndPassword(normalizedEmail, password)
                .addOnSuccessListener(result -> {
                    FirebaseUser firebaseUser = result.getUser();
                    if (firebaseUser == null) {
                        callback.onError("Unable to create the account right now.");
                        return;
                    }
                    String localRole = determineRoleForEmail(normalizedEmail);
                    databaseHelper.upsertUser(fullName, normalizedEmail, password, localRole);
                    createFirebaseUserProfile(firebaseUser, fullName, normalizedEmail, localRole, callback);
                })
                .addOnFailureListener(e -> callback.onError(
                        e.getLocalizedMessage() != null
                                ? e.getLocalizedMessage()
                                : "Unable to create the account right now."
                ));
    }

    private boolean isReservedAdminEmailOrAlias(String input) {
        if (input == null) return false;
        String trimmed = input.trim();
        return ADMIN_USERNAME.equalsIgnoreCase(trimmed) || ADMIN_CANONICAL_EMAIL.equalsIgnoreCase(trimmed);
    }

    /** Maps "admin" -> ADMIN_CANONICAL_EMAIL, otherwise returns trimmed input. */
    public static String normalizeEmailInput(String input) {
        if (input == null) return "";
        String trimmed = input.trim();
        if (ADMIN_USERNAME.equalsIgnoreCase(trimmed)) {
            return ADMIN_CANONICAL_EMAIL;
        }
        return trimmed;
    }

    /**
     * Keeps the UX "admin/admin" while Firebase uses a real password.
     * Only applies to the reserved admin username.
     */
    public static String normalizePasswordInput(String emailInput, String passwordInput) {
        if (passwordInput == null) return "";
        if (emailInput != null && ADMIN_USERNAME.equalsIgnoreCase(emailInput.trim())
                && ADMIN_PASSWORD.equals(passwordInput.trim())) {
            return ADMIN_CANONICAL_PASSWORD;
        }
        return passwordInput.trim();
    }

    private void fetchFirebaseUserProfile(FirebaseUser firebaseUser, String password, AuthCallback callback) {
        FirebaseFirestore.getInstance()
                .collection(USERS_COLLECTION)
                .document(firebaseUser.getUid())
                .get()
                .addOnSuccessListener(snapshot -> {
                    User user = buildUserFromFirebase(firebaseUser, snapshot);
                    // Cache the Firebase profile locally for offline logins on this device.
                    // If password is null (e.g., refresh), upsertUser() will not overwrite the stored password.
                    databaseHelper.upsertUser(
                            user.getFullName() != null ? user.getFullName() : "",
                            user.getEmail() != null ? user.getEmail() : "",
                            password,
                            user.getRole()
                    );
                    sessionManager.setLastProfileSyncAt(System.currentTimeMillis());
                    sessionManager.saveSession(
                            user.getFullName(),
                            user.getEmail(),
                            user.getRole(),
                            SessionManager.PROVIDER_FIREBASE
                    );
                    // Best-effort: restore user's saved scans after login/reinstall.
                    UserScansRepository.syncBestEffort(context);
                    callback.onSuccess(user);
                })
                .addOnFailureListener(e -> callback.onSuccess(
                        fallbackToLocalFirebaseUser(firebaseUser, password)
                ));
    }

    private void createFirebaseUserProfile(
            FirebaseUser firebaseUser,
            String fullName,
            String email,
            String role,
            RegistrationCallback callback
    ) {
        Map<String, Object> data = new HashMap<>();
        data.put("fullName", fullName);
        data.put("email", email);
        data.put("role", role);
        data.put("createdAt", String.valueOf(System.currentTimeMillis()));

        FirebaseFirestore.getInstance()
                .collection(USERS_COLLECTION)
                .document(firebaseUser.getUid())
                .set(data, SetOptions.merge())
                .addOnSuccessListener(unused -> callback.onSuccess(role))
                .addOnFailureListener(e -> callback.onSuccess(role));
    }

    @NonNull
    private User buildUserFromFirebase(FirebaseUser firebaseUser, DocumentSnapshot snapshot) {
        String email = firebaseUser.getEmail() != null ? firebaseUser.getEmail() : "";
        String fallbackName = firebaseUser.getDisplayName();
        if (fallbackName == null || fallbackName.trim().isEmpty()) {
            fallbackName = email;
        }

        String fullName = snapshot.exists() && snapshot.getString("fullName") != null
                ? snapshot.getString("fullName")
                : fallbackName;
        String role = snapshot.exists() && snapshot.getString("role") != null
                ? snapshot.getString("role")
                : UserRoles.USER;
        role = determineRoleForEmail(email, role);
        String createdAt = snapshot.exists() && snapshot.getString("createdAt") != null
                ? snapshot.getString("createdAt")
                : String.valueOf(System.currentTimeMillis());

        String normalizedRole = UserRoles.normalize(role);
        String storedRole = snapshot.exists() && snapshot.getString("role") != null
                ? UserRoles.normalize(snapshot.getString("role"))
                : "";

        if (!snapshot.exists() || !normalizedRole.equals(storedRole)) {
            Map<String, Object> fallbackProfile = new HashMap<>();
            fallbackProfile.put("fullName", fullName);
            fallbackProfile.put("email", email);
            fallbackProfile.put("role", normalizedRole);
            fallbackProfile.put("createdAt", createdAt);
            FirebaseFirestore.getInstance()
                    .collection(USERS_COLLECTION)
                    .document(firebaseUser.getUid())
                    .set(fallbackProfile, SetOptions.merge());
        }

        return new User(0, fullName, email, "", createdAt, role);
    }

    @NonNull
    private User fallbackToLocalFirebaseUser(FirebaseUser firebaseUser, String password) {
        String email = firebaseUser.getEmail() != null ? firebaseUser.getEmail() : "";
        User localUser = email.isEmpty() ? null : databaseHelper.getUserByEmail(email);

        String fullName;
        String role;
        if (localUser != null) {
            fullName = localUser.getFullName();
            role = determineRoleForEmail(email, localUser.getRole());
            databaseHelper.upsertUser(fullName, email, password, role);
        } else {
            String displayName = firebaseUser.getDisplayName();
            fullName = displayName != null && !displayName.trim().isEmpty() ? displayName.trim() : email;
            role = determineRoleForEmail(email);
            databaseHelper.upsertUser(fullName, email, password, role);
        }

        sessionManager.saveSession(fullName, email, role, SessionManager.PROVIDER_FIREBASE);
        return new User(0, fullName, email, "", String.valueOf(System.currentTimeMillis()), role);
    }

    private String determineLocalRole() {
        // New accounts should never be auto-promoted to admin.
        // Admin access is only via the reserved admin alias (admin/admin) which maps
        // to ADMIN_CANONICAL_EMAIL and is handled in determineRoleForEmail().
        return UserRoles.USER;
    }

    private String determineRoleForEmail(String email) {
        return determineRoleForEmail(email, determineLocalRole());
    }

    private String determineRoleForEmail(String email, String fallbackRole) {
        // Hard rule: ONLY the reserved canonical admin email can ever be admin.
        // Everyone else is always a normal user, even if Firestore/SQLite contains
        // a stale or incorrect "admin" role value.
        if (email == null) return UserRoles.USER;

        String normalizedEmail = email.trim().toLowerCase();
        if (ADMIN_CANONICAL_EMAIL.equals(normalizedEmail)) return UserRoles.ADMIN;

        return UserRoles.USER;
    }
}
