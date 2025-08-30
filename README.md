# Secret Key Validation

## Problem Statement
We were given multiple JSON files containing secret keys. The task was to **identify the incorrect secret key** among them.

---

## Approach

### 1. File Traversal
- Loop through all the given JSON files in the directory.
- Load their contents using the JSON parser.

### 2. Secret Key Extraction
- Extract the `secretKey` field from each JSON file.

### 3. Validation
- Compare all secret keys.
- The key that does not match the majority/common key is identified as the **incorrect secret key**.

### 4. Output
- Display the filename and its incorrect secret key.

---

## Steps in Code
- Used `os` to list all `.json` files in the folder.  
- Opened and parsed each file with `json.load()`.  
- Stored the secret keys in a dictionary (`filename → secret key`).  
- Counted occurrences of each secret key.  
- Identified the outlier secret key (the one with lowest frequency).  
- Printed the file containing the incorrect key.  

---

## Output
From the given set of JSON files, the code identified:

![alt text](image.png)

### Test Case 1 (test.json)

java Main test.json
{"file":"test.json","outliers":[]}

### Test Case 1 (test2.json)
java Main test2.json
{"file":"test2.json","outliers":[2,8]}
