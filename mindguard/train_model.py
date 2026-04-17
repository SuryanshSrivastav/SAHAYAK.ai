# train_model.py
# This trains a Random Forest to predict stress level from phone behavior

import pandas as pd
import numpy as np
from sklearn.ensemble import RandomForestClassifier
from sklearn.model_selection import GroupKFold, cross_val_score
from sklearn.metrics import classification_report, confusion_matrix, f1_score
import matplotlib.pyplot as plt
import seaborn as sns
import joblib
import json

# ============================================================
# STEP 1: Load the raw data and normalize it ourselves
#         (so we control what data normalization stats are
#          computed from — train users only)
# ============================================================

df_raw = pd.read_csv('data_raw.csv')
print(f"Loaded raw data: {df_raw.shape}")

FEATURE_COLS = [
    'total_screen_time_mins', 'num_unlocks', 'avg_session_duration_mins',
    'late_night_usage_mins', 'social_media_ratio', 'productivity_ratio',
    'entertainment_ratio', 'calls_made', 'calls_received', 'sms_sent',
    'sleep_duration', 'sleep_start_hour', 'sleep_consistency',
    'avg_typing_speed_cpm', 'pause_ratio'
]

LABEL_NAMES = {0: 'Low Stress', 1: 'Moderate Stress', 2: 'High Stress'}

READABLE_NAMES = {
    'total_screen_time_mins': 'Total Screen Time',
    'num_unlocks': 'Number of Phone Unlocks',
    'avg_session_duration_mins': 'Avg Session Duration',
    'late_night_usage_mins': 'Late Night Usage',
    'social_media_ratio': 'Social Media Usage Ratio',
    'productivity_ratio': 'Productivity App Usage',
    'entertainment_ratio': 'Entertainment App Usage',
    'calls_made': 'Outgoing Calls',
    'calls_received': 'Incoming Calls',
    'sms_sent': 'Messages Sent',
    'sleep_duration': 'Sleep Duration',
    'sleep_start_hour': 'Sleep Start Time',
    'sleep_consistency': 'Sleep Consistency',
    'avg_typing_speed_cpm': 'Typing Speed',
    'pause_ratio': 'Typing Pause Ratio'
}

# ============================================================
# STEP 2: Split by user — BEFORE computing any statistics
#         to avoid normalization leakage into test set
# ============================================================

all_users = df_raw['user_id'].unique()
np.random.seed(42)
np.random.shuffle(all_users)

split_idx = int(len(all_users) * 0.8)
train_users = set(all_users[:split_idx])
test_users  = set(all_users[split_idx:])

train_mask = df_raw['user_id'].isin(train_users)
test_mask  = df_raw['user_id'].isin(test_users)

df_train_raw = df_raw[train_mask]
df_test_raw  = df_raw[test_mask]

# ============================================================
# STEP 3: Compute normalization stats from TRAIN users only
#         then apply to both splits
# ============================================================

feature_mean = df_train_raw[FEATURE_COLS].mean()
feature_std  = df_train_raw[FEATURE_COLS].std().replace(0, 1)  # avoid div/0

def normalize(df_subset):
    return (df_subset[FEATURE_COLS] - feature_mean) / feature_std

X_train = normalize(df_train_raw)
y_train = df_train_raw['stress_label'].values
groups_train = df_train_raw['user_id'].values   # needed for GroupKFold

X_test = normalize(df_test_raw)
y_test = df_test_raw['stress_label'].values

print(f"Training samples : {len(X_train)} | Testing samples: {len(X_test)}")

# Quick label distribution check
print("\nLabel distribution (train):")
for label, name in LABEL_NAMES.items():
    count = (y_train == label).sum()
    print(f"  {name}: {count} ({count/len(y_train):.1%})")

print("\nLabel distribution (test):")
for label, name in LABEL_NAMES.items():
    count = (y_test == label).sum()
    print(f"  {name}: {count} ({count/len(y_test):.1%})")

# ============================================================
# STEP 4: Group-aware cross-validation on training set
#         GroupKFold ensures no user appears in both
#         train and validation folds
# ============================================================

model = RandomForestClassifier(
    n_estimators=200,
    max_depth=8,
    min_samples_split=10,
    random_state=42,
    n_jobs=-1
)

print("\nRunning 5-fold group cross-validation on training set...")
gkf = GroupKFold(n_splits=5)
cv_scores = cross_val_score(
    model, X_train, y_train,
    groups=groups_train,
    cv=gkf,
    scoring='f1_macro',
    n_jobs=-1
)
print(f"CV Macro F1: {cv_scores.mean():.3f} ± {cv_scores.std():.3f}")

# ============================================================
# STEP 5: Train final model on full training set
# ============================================================

print("\nTraining final model on full training set...")
model.fit(X_train, y_train)
print("Training complete!")

# ============================================================
# STEP 6: Evaluate on held-out test set
# ============================================================

y_pred = model.predict(X_test)

macro_f1 = f1_score(y_test, y_pred, average='macro')
print(f"\nTest Macro F1 : {macro_f1:.3f}")
print("\nDetailed Report:")
print(classification_report(y_test, y_pred, target_names=list(LABEL_NAMES.values())))

# ============================================================
# STEP 7: Confusion matrix
# ============================================================

cm = confusion_matrix(y_test, y_pred)
plt.figure(figsize=(8, 6))
sns.heatmap(cm, annot=True, fmt='d', cmap='Blues',
            xticklabels=list(LABEL_NAMES.values()),
            yticklabels=list(LABEL_NAMES.values()))
plt.title('Confusion Matrix')
plt.ylabel('Actual Stress Level')
plt.xlabel('Predicted Stress Level')
plt.tight_layout()
plt.savefig('confusion_matrix.png', dpi=150)
print("\nSaved: confusion_matrix.png")

# ============================================================
# STEP 8: Feature importance
# ============================================================

importances = model.feature_importances_
feature_importance_df = pd.DataFrame({
    'Feature': FEATURE_COLS,
    'Importance': importances
})
feature_importance_df['Feature'] = feature_importance_df['Feature'].map(READABLE_NAMES)
feature_importance_df = feature_importance_df.sort_values('Importance', ascending=True).reset_index(drop=True)

# Color top 3 predictors red — computed from sorted order, not index arithmetic
n = len(feature_importance_df)
colors = ['#ff4757' if i >= n - 3 else '#2ed573'
          for i in range(n)]

plt.figure(figsize=(10, 8))
plt.barh(feature_importance_df['Feature'], feature_importance_df['Importance'],
         color=colors, edgecolor='white')
plt.title('What signals matter most for stress detection\n(Red = top 3 predictors)',
          fontsize=14, fontweight='bold')
plt.xlabel('Feature Importance Score')
plt.tight_layout()
plt.savefig('feature_importance.png', dpi=150)
print("Saved: feature_importance.png")
plt.show()

# ============================================================
# STEP 9: Save the model and normalization stats
# ============================================================

joblib.dump(model, 'stress_model.pkl')
print("\nSaved: stress_model.pkl")

with open('feature_cols.json', 'w') as f:
    json.dump(FEATURE_COLS, f)

# Save train-only stats for use in dashboard at inference time
with open('feature_stats.json', 'w') as f:
    json.dump({
        'mean': feature_mean.to_dict(),
        'std': feature_std.to_dict()
    }, f)

print("Saved: feature_cols.json and feature_stats.json")
print("\nDone! Now run: streamlit run dashboard.py")