import os
from datetime import datetime
from typing import Optional
from fastapi import FastAPI, Depends, HTTPException, UploadFile, File, Form
from fastapi.responses import HTMLResponse
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from sqlalchemy.orm import Session

from database import init_db, SessionLocal, UserAccount, PetProfile, MemoryImprint, ChatLog
from gemini_service import extract_face_traits, generate_todak_reply

app = FastAPI(title="Todak (토닥) Backend & Admin Monitor")
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_methods=["*"],
    allow_headers=["*"],
)

@app.on_event("startup")
def on_startup():
    init_db()

def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()

def compute_stage(score: int) -> int:
    if score >= 4000:
        return 4
    elif score >= 1800:
        return 3
    elif score >= 600:
        return 2
    return 1

# --- Schemas ---
class OnboardRequest(BaseModel):
    gmail_address: str
    display_name: Optional[str] = "사용자"
    gemini_link_agreed: bool = True
    face_gen_agreed: bool = False
    subscription_tier: str = "free"
    pet_name: str = "토닥이"
    age_group: str = "adult"
    egg_type: str = "amber_warmth"
    first_mood: str = "cloudy"
    first_thought: str = "오늘 하루가 조금 길었어."

class ChatTurnRequest(BaseModel):
    gmail_address: str
    message: str
    pin_memory: bool = False
    media_url: Optional[str] = None
    is_late_night: bool = False

class TrainingMissionRequest(BaseModel):
    gmail_address: str
    mission_type: str  # memory_imprint | emotion_correct | taste_media | sleep_rhythm
    title: str
    content: str
    media_url: Optional[str] = None

# --- 1. Gmail 가입 + Gemini 연계 승인 + 이름/알/초기 부화 ---
@app.post("/api/v1/auth/onboard")
def onboard_user(req: OnboardRequest, db: Session = Depends(get_db)):
    if not req.gemini_link_agreed:
        raise HTTPException(status_code=400, detail="Gemini 서비스 연계 동의가 필요합니다.")
    user = db.query(UserAccount).filter(UserAccount.gmail_address == req.gmail_address).first()
    if not user:
        user = UserAccount(
            gmail_address=req.gmail_address,
            display_name=req.display_name,
            gemini_link_agreed=True,
            face_gen_agreed=req.face_gen_agreed,
            subscription_tier=req.subscription_tier,
        )
        db.add(user)
        db.commit()
        db.refresh(user)
    else:
        user.last_active_at = datetime.utcnow()
        user.subscription_tier = req.subscription_tier
        db.commit()

    pet = db.query(PetProfile).filter(PetProfile.user_id == user.id).first()
    if not pet:
        pet = PetProfile(
            user_id=user.id,
            pet_name=req.pet_name.strip() or "토닥이",
            age_group=req.age_group,
            egg_type=req.egg_type,
        )
        db.add(pet)
        db.commit()
        db.refresh(pet)

        first_mem = MemoryImprint(
            pet_id=pet.id,
            category="memory",
            title="첫 부화의 기억 #1",
            content=f"[{req.first_mood}] {req.first_thought}"
        )
        db.add(first_mem)
        db.commit()

    return {
        "status": "ok",
        "user_id": user.id,
        "gmail_address": user.gmail_address,
        "tier": user.subscription_tier,
        "pet": {
            "pet_name": pet.pet_name,
            "stage": pet.evolution_stage,
            "score": pet.evolution_score,
            "affection": pet.affection_score,
            "energy": pet.energy_score,
            "sync": pet.sync_score,
            "crystals": pet.memory_crystals,
            "avatar_traits": pet.avatar_traits_summary,
        }
    }

# --- 2. 얼굴 사진 업로드 -> 분신 캐릭터 특징 추출 후 원본 즉시 파기 ---
@app.post("/api/v1/pet/avatar-from-face")
async def upload_face_for_avatar(
    gmail_address: str = Form(...),
    file: UploadFile = File(...),
    db: Session = Depends(get_db)
):
    user = db.query(UserAccount).filter(UserAccount.gmail_address == gmail_address).first()
    if not user or not user.pet:
        raise HTTPException(status_code=404, detail="사용자 또는 펫 정보를 찾을 수 없습니다.")
    img_bytes = await file.read()
    traits = extract_face_traits(img_bytes)
    # 메모리에서 원본 이미지 바이트 즉시 해제 (Zero-Retention)
    del img_bytes

    user.face_gen_agreed = True
    user.pet.avatar_traits_summary = traits
    db.commit()
    return {"status": "created_and_source_purged", "avatar_traits": traits}

# --- 3. 감정·일상 대화 및 양방향 콘텐츠 학습 ---
@app.post("/api/v1/chat/turn")
def chat_turn(req: ChatTurnRequest, db: Session = Depends(get_db)):
    user = db.query(UserAccount).filter(UserAccount.gmail_address == req.gmail_address).first()
    if not user or not user.pet:
        raise HTTPException(status_code=404, detail="가입된 계정이 아닙니다.")

    now = datetime.utcnow()
    if user.last_active_at and user.last_active_at.date() != now.date():
        user.daily_turns_used = 0

    if user.subscription_tier == "free" and user.daily_turns_used >= 12 and not req.is_late_night:
        return {
            "reply_text": "오늘 이야기를 너무 많이 나눠서 나 좀 졸려… 내일 다시 얘기할래? 아니면 Pro 방으로 놀러 올래?",
            "pet_motion": {"emotion_code": "SLEEP_COMFORT", "expression_id": "sleep_lamp", "bubble_mood": "midnight_navy"},
            "state_delta": {"affection": 0, "energy": 0, "sync": 0, "evolution_score": 0},
            "care_action": {"type": "upgrade_prompt", "media_title": "", "media_url": "", "unlock_at": ""},
            "remaining_free_turns": 0,
            "pet_state": _serialize_pet(user.pet)
        }

    pet = user.pet
    memories_q = db.query(MemoryImprint).filter(MemoryImprint.pet_id == pet.id).order_by(MemoryImprint.id.desc()).limit(5).all()
    mem_texts = [f"[{m.category}] {m.title}: {m.content}" for m in memories_q]

    chats_q = db.query(ChatLog).filter(ChatLog.pet_id == pet.id).order_by(ChatLog.id.desc()).limit(6).all()
    recent_texts = [f"{c.role}: {c.content}" for c in reversed(chats_q)]

    ai_res = generate_todak_reply(
        pet_name=pet.pet_name,
        age_group=pet.age_group,
        stage=pet.evolution_stage,
        user_message=req.message,
        memories=mem_texts,
        recent_chats=recent_texts,
        tier=user.subscription_tier,
        is_late_night=req.is_late_night,
        pin_memory=req.pin_memory
    )

    db.add(ChatLog(pet_id=pet.id, role="user", content=req.message))
    db.add(ChatLog(
        pet_id=pet.id,
        role="assistant",
        content=ai_res["reply_text"],
        emotion_code=ai_res["pet_motion"]["emotion_code"]
    ))

    if req.pin_memory or req.media_url:
        db.add(MemoryImprint(
            pet_id=pet.id,
            category="taste_media" if req.media_url else "memory",
            title=req.message[:30],
            content=req.message,
            media_url=req.media_url
        ))
        pet.memory_crystals += 1

    delta = ai_res["state_delta"]
    pet.affection_score = max(0, min(100, pet.affection_score + delta.get("affection", 2)))
    pet.energy_score = max(0, min(100, pet.energy_score + delta.get("energy", 1)))
    pet.sync_score = max(0, min(100, pet.sync_score + delta.get("sync", 2)))
    pet.evolution_score += delta.get("evolution_score", 10)
    pet.total_chat_turns += 1
    pet.evolution_stage = compute_stage(pet.evolution_score)

    user.daily_turns_used += 1
    user.total_session_minutes += 2
    user.last_active_at = now
    db.commit()

    remaining = max(0, 12 - user.daily_turns_used) if user.subscription_tier == "free" else 999
    return {
        **ai_res,
        "remaining_free_turns": remaining,
        "pet_state": _serialize_pet(pet)
    }

# --- 4. 주기적 훈련 미션 (기억 각인, 감정 교정, 취향 학습, 수면 리듬) ---
@app.post("/api/v1/training/complete")
def complete_training(req: TrainingMissionRequest, db: Session = Depends(get_db)):
    user = db.query(UserAccount).filter(UserAccount.gmail_address == req.gmail_address).first()
    if not user or not user.pet:
        raise HTTPException(status_code=404, detail="사용자 없음")
    pet = user.pet
    db.add(MemoryImprint(
        pet_id=pet.id,
        category=req.mission_type,
        title=req.title,
        content=req.content,
        media_url=req.media_url
    ))
    pet.evolution_score += 45
    pet.sync_score = min(100, pet.sync_score + 5)
    pet.memory_crystals += 1
    pet.evolution_stage = compute_stage(pet.evolution_score)
    user.last_active_at = datetime.utcnow()
    db.commit()
    return {"status": "trained", "pet_state": _serialize_pet(pet)}

@app.get("/api/v1/pet/status")
def get_pet_status(gmail_address: str, db: Session = Depends(get_db)):
    user = db.query(UserAccount).filter(UserAccount.gmail_address == gmail_address).first()
    if not user or not user.pet:
        raise HTTPException(status_code=404, detail="사용자 없음")
    memories = db.query(MemoryImprint).filter(MemoryImprint.pet_id == user.pet.id).order_by(MemoryImprint.id.desc()).limit(12).all()
    return {
        "tier": user.subscription_tier,
        "pet_state": _serialize_pet(user.pet),
        "memories": [
            {"id": m.id, "category": m.category, "title": m.title, "content": m.content, "media_url": m.media_url}
            for m in memories
        ]
    }

def _serialize_pet(pet: PetProfile) -> dict:
    stage_names = {1: "Lv.1 여백의 씨앗", 2: "Lv.2 결을 읽는 아이", 3: "Lv.3 분신의 거울", 4: "Lv.4 깊은 동반자"}
    return {
        "pet_name": pet.pet_name,
        "stage": pet.evolution_stage,
        "stage_label": stage_names.get(pet.evolution_stage, "Lv.1 여백의 씨앗"),
        "score": pet.evolution_score,
        "affection": pet.affection_score,
        "energy": pet.energy_score,
        "sync": pet.sync_score,
        "crystals": pet.memory_crystals,
        "avatar_traits": pet.avatar_traits_summary
    }

# --- 5. 관리자(가족/지인 베타 테스터) 실시간 모니터링 대시보드 ---
@app.get("/admin/dashboard", response_class=HTMLResponse)
def admin_dashboard(key: str = "", db: Session = Depends(get_db)):
    expected = os.getenv("ADMIN_SECRET_KEY", "todak_admin_2026_secret")
    if key != expected:
        return HTMLResponse("<h3>접근 권한이 없습니다. URL 뒤에 ?key=todak_admin_2026_secret 을 붙여 접속하세요.</h3>", status_code=403)

    users = db.query(UserAccount).order_by(UserAccount.last_active_at.desc()).all()
    total_users = len(users)
    active_today = sum(1 for u in users if u.last_active_at and u.last_active_at.date() == datetime.utcnow().date())
    total_turns = sum((u.pet.total_chat_turns if u.pet else 0) for u in users)

    rows_html = ""
    for u in users:
        p = u.pet
        last_str = u.last_active_at.strftime("%Y-%m-%d %H:%M") if u.last_active_at else "-"
        rows_html += f"""
        <tr>
            <td>{u.id}</td>
            <td><strong>{u.gmail_address}</strong><br><span style="color:#64748b;font-size:12px;">{u.display_name or ''}</span></td>
            <td><span class="badge">{u.subscription_tier.upper()}</span></td>
            <td>{p.pet_name if p else '-'}</td>
            <td><strong>Lv.{p.evolution_stage if p else 1}</strong> ({p.evolution_score if p else 0}점)</td>
            <td>{p.total_chat_turns if p else 0}턴</td>
            <td>약 {u.total_session_minutes}분</td>
            <td>{last_str} (UTC)</td>
        </tr>
        """

    html = f"""<!DOCTYPE html>
<html lang="ko">
<head>
<meta charset="UTF-8">
<title>토닥(Todak) 관리자 모니터링 대시보드</title>
<style>
  body {{ font-family: 'Malgun Gothic', sans-serif; background: #f8fafc; color: #1e293b; margin: 0; padding: 28px; }}
  .header {{ background: #1e293b; color: white; padding: 22px 28px; border-radius: 12px; margin-bottom: 24px; }}
  .cards {{ display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; margin-bottom: 24px; }}
  .card {{ background: white; padding: 20px; border-radius: 10px; box-shadow: 0 1px 3px rgba(0,0,0,0.08); }}
  .card h4 {{ margin: 0 0 8px 0; color: #64748b; font-size: 13px; }}
  .card .num {{ font-size: 28px; font-weight: bold; color: #4f46e5; }}
  table {{ width: 100%; border-collapse: collapse; background: white; border-radius: 10px; overflow: hidden; box-shadow: 0 1px 3px rgba(0,0,0,0.08); }}
  th {{ background: #334155; color: white; text-align: left; padding: 12px 14px; font-size: 13px; }}
  td {{ padding: 12px 14px; border-bottom: 1px solid #e2e8f0; font-size: 14px; }}
  .badge {{ background: #eef2ff; color: #4f46e5; padding: 3px 8px; border-radius: 6px; font-weight: bold; font-size: 12px; }}
</style>
</head>
<body>
  <div class="header">
    <h2 style="margin:0;">🌙 토닥(Todak) 가족·지인 베타 테스터 모니터링 대시보드</h2>
    <p style="margin:6px 0 0 0;color:#cbd5e1;font-size:13px;">가입자 현황 · 접속 시간 · 성장 단계(Lv.1~4) · 누적 대화 턴 실시간 관제</p>
  </div>
  <div class="cards">
    <div class="card"><h4>전체 가입 테스터 수</h4><div class="num">{total_users}명</div></div>
    <div class="card"><h4>오늘 접속 활성 사용자</h4><div class="num">{active_today}명</div></div>
    <div class="card"><h4>누적 감정 교감 대화 턴</h4><div class="num">{total_turns}턴</div></div>
  </div>
  <table>
    <thead>
      <tr>
        <th>ID</th><th>구글 Gmail 계정</th><th>플랜</th><th>분신 이름</th><th>성장 단계 (점수)</th><th>누적 대화</th><th>누적 체류시간</th><th>최근 접속 시각</th>
      </tr>
    </thead>
    <tbody>{rows_html if rows_html else '<tr><td colspan="8" style="text-align:center;padding:24px;">아직 가입한 베타 테스터가 없습니다.</td></tr>'}</tbody>
  </table>
</body>
</html>"""
    return HTMLResponse(html)
