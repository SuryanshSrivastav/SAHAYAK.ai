# convert_to_tflite.py
# Run this AFTER train_model.py

import joblib
import numpy as np
import json
import tensorflow as tf
import pandas as pd

# Load the trained sklearn model to get training data
df = pd.read_csv('data_raw.csv')

FEATURE_COLS = [
    'total_screen_time_mins',
    'num_unlocks',
    'avg_session_duration_mins',
    'late_night_usage_mins',
    'social_media_ratio',
    'productivity_ratio',
    'entertainment_ratio',
    'calls_made',
    'calls_received',
    'sms_sent',
    'sleep_duration',
    'sleep_start_hour',
    'sleep_consistency',
    'avg_typing_speed_cpm',
    'pause_ratio'
]

# Load normalization stats from training
with open('feature_stats.json', 'r') as f:
    feature_stats = json.load(f)

feature_mean = pd.Series(feature_stats['mean'])
feature_std = pd.Series(feature_stats['std'])

# Normalize the data the same way as sklearn model
X = ((df[FEATURE_COLS] - feature_mean) / feature_std).values.astype(np.float32)
y = df['stress_label'].values

# One-hot encode labels
y_encoded = tf.keras.utils.to_categorical(y, num_classes=3)

# Build a simple neural network
model_tf = tf.keras.Sequential([
    tf.keras.layers.Input(shape=(15,)),
    tf.keras.layers.Dense(64, activation='relu'),
    tf.keras.layers.Dropout(0.3),
    tf.keras.layers.Dense(32, activation='relu'),
    tf.keras.layers.Dense(3, activation='softmax')
])

model_tf.compile(
    optimizer='adam',
    loss='categorical_crossentropy',
    metrics=['accuracy']
)

model_tf.fit(
    X,
    y_encoded,
    epochs=50,
    batch_size=32,
    validation_split=0.2,
    verbose=1
)

# Save TFLite
converter = tf.lite.TFLiteConverter.from_keras_model(model_tf)
converter.optimizations = [tf.lite.Optimize.DEFAULT]
tflite_model = converter.convert()

with open('stress_model.tflite', 'wb') as f:
    f.write(tflite_model)

print("Saved stress_model.tflite")
print(f"File size: {len(tflite_model) / 1024:.1f} KB")
print("Copy this file to: app/src/main/assets/stress_model.tflite")