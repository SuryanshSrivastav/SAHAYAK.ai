import joblib, json
import pandas as pd

try:
    model = joblib.load('stress_model.pkl')
    with open('feature_cols.json', 'r') as f:
        feature_cols = json.load(f)
    print("Feature cols:")
    for i, c in enumerate(feature_cols):
        print(f"  {i}: {c}")

    features = [
        100, 20, 3, 5,      # low screen time, unlocks, session, late night
        0.1, 0.5, 0.4,      # low social, high productivity
        5, 6, 25,           # high calls
        8.0, 22, 0.9,       # good sleep
        70, 0.1             # high typing speed, low pause
    ]

    with open('feature_stats.json', 'r') as f:
        feature_stats = json.load(f)

    X_input = pd.DataFrame([features], columns=feature_cols)
    X_input = (X_input - pd.Series(feature_stats['mean'])) / pd.Series(feature_stats['std'])
    
    print("X_input:")
    print(X_input)
    
    prediction = model.predict(X_input)[0]
    print("Prediction:", prediction)

except Exception as e:
    import traceback
    traceback.print_exc()
