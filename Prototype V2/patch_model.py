import tensorflow as tf
from tensorflow.lite.tools import flatbuffer_utils

filepath = 'app/src/main/assets/stress_model.tflite'
print("Reading model...")
model = flatbuffer_utils.read_model(filepath)

patched = False
for i, op_code in enumerate(model.operatorCodes):
    if hasattr(op_code, 'version') and op_code.version > 4:
        print(f"Patching OpCode {i} (code {op_code.builtinCode}) version from {op_code.version} to 4")
        op_code.version = 4
        patched = True

if patched:
    print("Writing patched model...")
    flatbuffer_utils.write_model(model, filepath)
    print("Patch successful!")
else:
    print("No patching needed.")
