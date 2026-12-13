FROM python:3.13-slim
WORKDIR /app
COPY requirements.txt exporter.py ./
RUN pip install --no-cache-dir -r requirements.txt
USER 65534:65534
EXPOSE 9108
CMD ["python", "exporter.py"]
