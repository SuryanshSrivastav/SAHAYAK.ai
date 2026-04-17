import joblib, json
import pandas as pd

try:
    model = joblib.load('stress_model.pkl')
    with open('feature_cols.json', 'r') as f:
        feature_cols = json.load(f)
    print("Feature cols length:", len(feature_cols))
    print("Feature cols:", feature_cols)
    with open('feature_stats.json', 'r') as f:
        stats = json.load(f)
    print("Stats keys:", stats.keys())
    print("Stats mean len:", len(stats['mean']))
except Exception as e:
    print("Error:", e)
