# dashboard.py
# Run with: streamlit run dashboard.py

import streamlit as st
import pandas as pd
import numpy as np
import plotly.graph_objects as go
import plotly.express as px
import joblib
import json
from datetime import datetime, timedelta
import random

# ============================================================
# Page config
# ============================================================

st.set_page_config(
    page_title="MindGuard",
    page_icon="🧠",
    layout="wide",
    initial_sidebar_state="expanded"
)

# ============================================================
# CSS
# ============================================================

st.markdown("""
<style>
.main { background-color: #0e1117; }
.metric-card {
    background: linear-gradient(135deg, #1a1a2e, #16213e);
    border: 1px solid #0f3460;
    border-radius: 12px;
    padding: 20px;
    text-align: center;
    margin: 5px;
}
.metric-value { font-size: 2.5rem; font-weight: bold; }
.metric-label { font-size: 0.9rem; color: #888; margin-top: 5px; }
.alert-high { border-left: 4px solid #ff4757; padding: 10px; margin: 5px 0; background: rgba(255,71,87,0.1); }
.alert-medium { border-left: 4px solid #ffa502; padding: 10px; margin: 5px 0; background: rgba(255,165,2,0.1); }
.alert-ok { border-left: 4px solid #2ed573; padding: 10px; margin: 5px 0; background: rgba(46,213,115,0.1); }
</style>
""", unsafe_allow_html=True)

# ============================================================
# Load model
# ============================================================

@st.cache_resource
def load_model():
    try:
        model = joblib.load('stress_model.pkl')
        with open('feature_cols.json', 'r') as f:
            feature_cols = json.load(f)
        with open('feature_stats.json', 'r') as f:
            stats = json.load(f)
        return model, feature_cols, stats
    except:
        return None, None, None

model, feature_cols, feature_stats = load_model()

# ============================================================
# Demo data
# ============================================================

@st.cache_data
def generate_demo_history():
    dates = [datetime.now() - timedelta(days=i) for i in range(13, -1, -1)]
    stress_scores = [25, 30, 28, 35, 55, 72, 78, 80, 65, 45, 38, 30, 25, 28]

    data = []
    for date, stress in zip(dates, stress_scores):
        data.append({
            'date': date.strftime('%b %d'),
            'stress_score': stress,
            'screen_time': 180 + stress * 0.8 + random.randint(-20, 20),
            'unlocks': 28 + int(stress * 0.3),
            'social_ratio': 0.25 + stress * 0.002,
            'sleep_hours': 7.5 - stress * 0.02,
            'calls': max(0, 4 - int(stress * 0.03)),
        })

    return pd.DataFrame(data)

history_df = generate_demo_history()

# ============================================================
# Sidebar
# ============================================================

page = st.sidebar.radio("Navigation", [
    "Dashboard",
    "Live Analysis",
    "Behavioral Insights",
    "Coping Strategies",
    "About the Model"
])

# ============================================================
# Dashboard
# ============================================================

if page == "Dashboard":
    st.title("MindGuard Dashboard")

    today = history_df.iloc[-1]
    fig = go.Figure()

    fig.add_trace(go.Scatter(
        x=history_df['date'],
        y=history_df['stress_score'],
        mode='lines+markers'
    ))

    st.plotly_chart(fig, width='stretch')

# ============================================================
# Live Analysis
# ============================================================

elif page == "Live Analysis":

    screen_time = st.slider("Screen Time", 30, 600, 250)
    num_unlocks = st.slider("Phone Unlocks", 5, 150, 45)
    avg_session = st.slider("Avg Session Duration", 1, 60, 8)
    late_night = st.slider("Late Night Usage", 0, 120, 30)

    social_ratio = st.slider("Social Media %", 0, 100, 35) / 100
    productivity_ratio = st.slider("Productivity %", 0, 100, 20) / 100
    entertainment_ratio = 1 - social_ratio - productivity_ratio

    calls_made = st.slider("Calls Made", 0, 20, 3)
    calls_received = st.slider("Calls Received", 0, 20, 4)
    sms_sent = st.slider("Messages Sent", 0, 100, 15)

    sleep_hours = st.slider("Sleep Hours", 2.0, 12.0, 6.5)
    sleep_start = st.slider("Sleep Start Hour", 20, 30, 23)
    sleep_consistency = st.slider("Sleep Consistency", 0, 100, 60) / 100

    typing_speed = st.slider("Typing Speed", 10, 120, 55)
    pause_ratio = st.slider("Pause Ratio", 0, 80, 25) / 100

    if st.button("Predict Stress Level"):

        features = [
            screen_time, num_unlocks, avg_session, late_night,
            social_ratio, productivity_ratio, entertainment_ratio,
            calls_made, calls_received, sms_sent,
            sleep_hours, sleep_start, sleep_consistency,
            typing_speed, pause_ratio
        ]

        if model:
            X_input = pd.DataFrame([features], columns=feature_cols)
            # Normalize using global stats
            X_input = (X_input - pd.Series(feature_stats['mean'])) / pd.Series(feature_stats['std'])
            prediction = model.predict(X_input)[0]
        else:
            prediction = 1

        st.success(f"Predicted Stress Level: {prediction}")

# ============================================================
# Other pages simplified (no logic change, just fixed errors)
# ============================================================

elif page == "Behavioral Insights":
    st.title("Behavioral Insights")

elif page == "Coping Strategies":
    st.title("Coping Strategies")

elif page == "About the Model":
    st.title("About the Model")


