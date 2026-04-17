

import pandas as pd
import numpy as np
import os

# ============================================================
# OPTION A: Use GLOBEM dataset (recommended for hackathon)
# ============================================================

def load_globem_data(filepath):
    df = pd.read_csv(filepath)
    print(f"Loaded {len(df)} rows and {len(df.columns)} columns")
    print(f"Columns: {list(df.columns)}")
    return df


def create_synthetic_dataset():
    np.random.seed(42)
    n_samples = 1000

    data = []
    for user_id in range(100):
        baseline_screen_time = np.random.normal(180, 60)
        baseline_social_usage = np.random.uniform(0.1, 0.5)
        baseline_calls = np.random.randint(1, 8)
        baseline_sleep = np.random.normal(7, 1)

        for day in range(10):
            stress_level = np.random.choice([0, 1, 2], p=[0.5, 0.35, 0.15])

            if stress_level == 0:
                multiplier = 1.0
                sleep_reduction = 0
                social_increase = 0
            elif stress_level == 1:
                multiplier = 1.3
                sleep_reduction = 0.5
                social_increase = 0.1
            else:
                multiplier = 1.7
                sleep_reduction = 1.5
                social_increase = 0.2

            row = {
                'user_id': user_id,
                'day': day,
                'stress_label': stress_level,

                # Screen behavior
                'total_screen_time_mins': max(0, baseline_screen_time * multiplier + np.random.normal(0, 20)),
                'num_unlocks': int(max(1, (baseline_screen_time / 5) * multiplier + np.random.normal(0, 5))),
                'avg_session_duration_mins': max(1, baseline_screen_time / 30 * (1 / multiplier) + np.random.normal(0, 2)),
                'late_night_usage_mins': max(0, 20 * multiplier + np.random.normal(0, 10)),

                # App usage
                'social_media_ratio': min(1, max(0, baseline_social_usage + social_increase + np.random.normal(0, 0.05))),
                'productivity_ratio': max(0, 0.3 - social_increase + np.random.normal(0, 0.05)),
                'entertainment_ratio': max(0, 0.2 + np.random.normal(0, 0.05)),

                # Communication
                'calls_made': max(0, int(baseline_calls / multiplier + np.random.normal(0, 1))),
                'calls_received': max(0, int(baseline_calls * 0.8 + np.random.normal(0, 1))),
                'sms_sent': max(0, int(20 / multiplier + np.random.normal(0, 5))),

                # Sleep
                'sleep_duration': max(3, baseline_sleep - sleep_reduction + np.random.normal(0, 0.5)),
                'sleep_start_hour': 23 + sleep_reduction + np.random.normal(0, 0.5),
                'sleep_consistency': max(0, 1 - (sleep_reduction * 0.3) + np.random.normal(0, 0.1)),

                # Typing
                'avg_typing_speed_cpm': max(10, 60 - (multiplier - 1) * 20 + np.random.normal(0, 5)),
                'pause_ratio': min(1, 0.2 * multiplier + np.random.normal(0, 0.05)),
            }

            data.append(row)

    df = pd.DataFrame(data)
    print(f"Created synthetic dataset: {len(df)} rows")
    print(f"Stress distribution:\n{df['stress_label'].value_counts()}")
    return df


def normalize_per_user(df):
    feature_cols = [
        'total_screen_time_mins', 'num_unlocks', 'avg_session_duration_mins',
        'late_night_usage_mins', 'social_media_ratio', 'productivity_ratio',
        'entertainment_ratio', 'calls_made', 'calls_received', 'sms_sent',
        'sleep_duration', 'sleep_start_hour', 'sleep_consistency',
        'avg_typing_speed_cpm', 'pause_ratio'
    ]

    df_normalized = df.copy()
    df_normalized[feature_cols] = df_normalized[feature_cols].astype(float)

    for user_id in df['user_id'].unique():
        user_mask = df['user_id'] == user_id
        user_data = df[user_mask][feature_cols]

        user_mean = user_data.mean()
        user_std = user_data.std().replace(0, 1)

        df_normalized.loc[user_mask, feature_cols] = (user_data - user_mean) / user_std

    print("Normalization complete — each person compared to their own baseline")
    return df_normalized


# Run script
if __name__ == "__main__":
    df_raw = create_synthetic_dataset()
    df_normalized = normalize_per_user(df_raw)

    df_raw.to_csv('data_raw.csv', index=False)
    df_normalized.to_csv('data_normalized.csv', index=False)

    print("\nSaved: data_raw.csv and data_normalized.csv")
    print("Now run: python train_model.py")