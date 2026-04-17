import tensorflow as tf
import numpy as np

interpreter = tf.lite.Interpreter(model_path='app/src/main/assets/stress_model.tflite')
interpreter.allocate_tensors()

input_details = interpreter.get_input_details()
output_details = interpreter.get_output_details()

# Calm profile
calm = np.array([[90, 18, 4, 5, 0.10, 0.45, 0.35, 4, 3, 8, 7.5, 22.5, 0.85, 52, 0.60]], dtype=np.float32)

# Mixed profile
mixed = np.array([[200, 38, 5.5, 25, 0.30, 0.25, 0.40, 2, 2, 12, 6, 23.5, 0.55, 45, 0.45]], dtype=np.float32)

# Stressed profile
stressed = np.array([[330, 62, 3, 55, 0.50, 0.10, 0.35, 1, 1, 5, 4.5, 1.5, 0.30, 68, 0.25]], dtype=np.float32)

# All zeros (emulator default)
zeros = np.array([[0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]], dtype=np.float32)

for name, vec in [("ZEROS", zeros), ("CALM", calm), ("MIXED", mixed), ("STRESSED", stressed)]:
    interpreter.set_tensor(input_details[0]['index'], vec)
    interpreter.invoke()
    probs = interpreter.get_tensor(output_details[0]['index'])[0]
    pLow, pMod, pHigh = probs[0], probs[1], probs[2]
    score = int(pLow * 10 + pMod * 50 + pHigh * 90)
    label = "Low" if score <= 30 else ("Moderate" if score <= 60 else "High")
    print(f"{name:10s} -> probs=[{pLow:.4f}, {pMod:.4f}, {pHigh:.4f}]  score={score}  label={label}")
