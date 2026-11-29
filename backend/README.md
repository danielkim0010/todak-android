# Todak 백엔드 (Kor01)

FastAPI 기반 Android 앱용 백엔드 시작 프로젝트입니다.

## 로컬 실행

```bash
cd backend
python -m venv .venv
source .venv/bin/activate  # Windows PowerShell: .venv\\Scripts\\Activate.ps1
pip install -r requirements.txt
uvicorn main:app --reload
```

- 상태 확인: http://127.0.0.1:8000/health
- API 문서: http://127.0.0.1:8000/docs

## Render 배포

저장소 루트의 `render.yaml`에 Render Web Service 설정을 넣었습니다. Render에서 **New + → Blueprint**를 선택하고 `danielkim0010/todak-android` 저장소를 연결하면 설정을 불러올 수 있습니다. 서비스 이름은 `todak-kor01`로 지정했으며, 실제 `https://todak-kor01.onrender.com` 주소는 Render에서 이름 사용 가능 여부를 확인한 후 만들어집니다.

Web Service를 직접 만들 경우:

- Root Directory: `backend`
- Build Command: `pip install -r requirements.txt`
- Start Command: `uvicorn main:app --host 0.0.0.0 --port $PORT`
- Environment Variables: `GEMINI_API_KEY`, `ADMIN_SECRET_KEY`

`ADMIN_SECRET_KEY`에는 공개되거나 예측 가능한 값을 사용하지 말고, Render 대시보드에서 충분히 긴 임의 문자열을 설정하세요. 비밀키를 GitHub 코드나 채팅에 올리지 마세요. 현재는 백엔드 시작용 기본 API만 있으며, Gemini API 호출 및 앱의 실제 기능은 별도로 구현해야 합니다.
