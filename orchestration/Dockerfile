FROM prefecthq/prefect:3.0.10-python3.12
WORKDIR /flows
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt
COPY flows.py .
CMD ["python", "flows.py"]
