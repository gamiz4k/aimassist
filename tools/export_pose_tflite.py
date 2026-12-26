from ultralytics import YOLO
YOLO("yolov8n-pose.pt").export(format="tflite", imgsz=320, half=False)
print("ok")
