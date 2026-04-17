import tensorflow as tf

def main():
    try:
        print('TF Version:', tf.__version__)
        interpreter = tf.lite.Interpreter(model_path='app/src/main/assets/stress_model.tflite')
        interpreter.allocate_tensors()
        
        print("\n--- INPUT DETAILS ---")
        for detail in interpreter.get_input_details():
            print(f"Name: {detail['name']}, Shape: {detail['shape']}, Dtype: {detail['dtype']}")
            
        print("\n--- OUTPUT DETAILS ---")
        for detail in interpreter.get_output_details():
            print(f"Name: {detail['name']}, Shape: {detail['shape']}, Dtype: {detail['dtype']}")
            
    except Exception as e:
        print(f"Error: {e}")

if __name__ == '__main__':
    main()
