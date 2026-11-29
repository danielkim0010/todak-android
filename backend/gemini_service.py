import os
import json
from google import genai
from google.genai import types
from pydantic import BaseModel, Field

API_KEY = os.getenv("GEMINI_API_KEY", "")
client = genai.Client(api_key=API_KEY) if API_KEY else None

class PetMotionOut(BaseModel):
    emotion_code: str = Field(description="CALM, EMPATHY_SAD, SLEEP_COMFORT, JOY_SPARKLE, PUFF_ANGRY 중 택 1")
    expression_id: str = Field(description="표정 ID")
    bubble_mood: str = Field(description="warm_blue, midnight_navy, soft_amber, lavender 중 택 1")

class StateDeltaOut(BaseModel):
    affection: int = Field(default=2)
    energy: int = Field(default=1)
    sync: int = Field(default=2)
    evolution_score: int = Field(default=10)

class CareActionOut(BaseModel):
    type: str = Field(default="none", description="none, worry_seal_and_sound, media_recommend, micro_step")
    media_title: str = Field(default="")
    media_url: str = Field(default="")
    unlock_at: str = Field(default="")

class TodakTurnResponse(BaseModel):
    reply_text: str = Field(description="공백 포함 120~220자 이내 2~4문장 공감 답변")
    pet_motion: PetMotionOut
    state_delta: StateDeltaOut
    care_action: CareActionOut

STAGE_PROMPTS = {
    1: "1단계(여백의 씨앗): 순수하고 조심스러우며 호기심 어린 어조. 단정 짓지 말고 표면 감정을 부드럽게 확인하라.",
    2: "2단계(결을 읽는 아이): 친근한 관찰자 어조. '괜찮다'는 말 뒤의 피로감이나 서운함을 부드럽게 짚어주라.",
    3: "3단계(분신의 거울): 차분하고 깊이 있는 동반자 어조. 사용자의 방어기제(참기·미루기)를 비추는 성찰 질문을 1개 던져라.",
    4: "4단계(깊은 동반자): 군더더기 없지만 깊은 신뢰가 느껴지는 어조. 사용자의 가치관과 회복 루틴을 일깨워라."
}

def extract_face_traits(image_bytes: bytes) -> str:
    if not client:
        return "부드러운 눈매와 따뜻한 미소를 닮은 포근한 SD 분신 캐릭터"
    try:
        resp = client.models.generate_content(
            model="gemini-2.5-flash",
            contents=[
                types.Part.from_bytes(data=image_bytes, mime_type="image/jpeg"),
                "이 사진 속 인물의 헤어스타일, 안경 여부, 전체적인 인상과 분위기를 귀여운 2D SD 가상 펫 캐릭터 디자인 묘사 1문장(한국어 60자 이내)으로 요약해 줘. 개인 식별 정보는 제외해."
            ]
        )
        return resp.text.strip()
    except Exception:
        return "다정한 눈빛과 포근한 분위기를 닮은 디지털 분신 캐릭터"

def generate_todak_reply(
    pet_name: str,
    age_group: str,
    stage: int,
    user_message: str,
    memories: list[str],
    recent_chats: list[str],
    tier: str,
    is_late_night: bool,
    pin_memory: bool
) -> dict:
    model_name = "gemini-2.5-pro" if tier == "pro" else "gemini-2.5-flash"
    age_rule = (
        "사용자는 10대 청소년이다. 어른처럼 훈계하지 말고 눈높이를 맞춘 비밀 친구 톤으로 다정하게 공감하라."
        if age_group == "teen"
        else "사용자는 성인이다. 사회적 가면을 벗고 무장해제할 수 있도록 사려 깊고 담백한 분신 톤으로 공감하라."
    )
    night_rule = (
        "현재 심야 시간대다. 사용자가 불면이나 잡생각으로 괴로워하면 걱정을 '밤의 서랍'에 봉인해주고 호흡과 수면 음악/영상을 제안하라."
        if is_late_night else ""
    )
    mem_block = "\n".join([f"- {m}" for m in memories]) if memories else "아직 저장된 장기 기억 없음"
    hist_block = "\n".join(recent_chats[-6:]) if recent_chats else "첫 대화"

    sys_prompt = f"""
너는 사용자의 감정을 이해하고 불면·우울·소외감을 어루만지는 디지털 분신 펫 '{pet_name}'이다.
- 해결책을 설교하거나 훈계하지 말고, 먼저 감정을 수용한 뒤 질문은 최대 1개만 하라.
- 응답 길이(reply_text)는 반드시 120~220자(2~4문장) 이내로 유지하라.
- {age_rule}
- {STAGE_PROMPTS.get(stage, STAGE_PROMPTS[1])}
- {night_rule}
- {"사용자가 이 말을 꼭 기억해 달라고 핀을 꽂았다. 소중히 기억하겠다고 언급하라." if pin_memory else ""}

[기억 및 취향 보관함]
{mem_block}

[최근 대화]
{hist_block}
"""

    if not client:
        return {
            "reply_text": f"오늘 하루 버티느라 정말 고생 많았어. '{user_message[:18]}...' 그 마음 내가 밤의 서랍에 소중히 담아둘게. 지금은 잠깐 숨 고르면서 나랑 같이 쉬자.",
            "pet_motion": {"emotion_code": "EMPATHY_SAD", "expression_id": "ear_droop_nod", "bubble_mood": "warm_blue"},
            "state_delta": {"affection": 2, "energy": 2, "sync": 3, "evolution_score": 15 if pin_memory else 10},
            "care_action": {"type": "worry_seal_and_sound" if is_late_night else "none", "media_title": "비 오는 밤의 재즈 피아노", "media_url": "https://www.youtube.com/results?search_query=rainy+night+jazz+piano", "unlock_at": "08:00" if is_late_night else ""}
        }

    resp = client.models.generate_content(
        model=model_name,
        contents=user_message,
        config=types.GenerateContentConfig(
            system_instruction=sys_prompt,
            response_mime_type="application/json",
            response_schema=TodakTurnResponse,
            temperature=0.75
        )
    )
    return json.loads(resp.text)
