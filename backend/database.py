import os
from datetime import datetime
from sqlalchemy import create_engine, Column, Integer, String, Text, DateTime, Boolean, ForeignKey
from sqlalchemy.orm import declarative_base, sessionmaker, relationship

DATABASE_URL = os.getenv("DATABASE_URL", "sqlite:///./todak_beta.db")
connect_args = {"check_same_thread": False} if DATABASE_URL.startswith("sqlite") else {}

engine = create_engine(DATABASE_URL, connect_args=connect_args)
SessionLocal = sessionmaker(autocommit=False, autoflush=False, bind=engine)
Base = declarative_base()

class UserAccount(Base):
    __tablename__ = "users_auth_consents"
    id = Column(Integer, primary_key=True, index=True)
    gmail_address = Column(String(120), unique=True, index=True, nullable=False)
    display_name = Column(String(80), nullable=True)
    gemini_link_agreed = Column(Boolean, default=True)
    face_gen_agreed = Column(Boolean, default=False)
    subscription_tier = Column(String(20), default="free")  # free | pro
    daily_turns_used = Column(Integer, default=0)
    last_active_at = Column(DateTime, default=datetime.utcnow)
    total_session_minutes = Column(Integer, default=1)
    created_at = Column(DateTime, default=datetime.utcnow)

    pet = relationship("PetProfile", back_populates="owner", uselist=False)

class PetProfile(Base):
    __tablename__ = "pet_profiles"
    id = Column(Integer, primary_key=True, index=True)
    user_id = Column(Integer, ForeignKey("users_auth_consents.id"), unique=True)
    pet_name = Column(String(40), default="토닥이")
    age_group = Column(String(20), default="adult")  # teen | adult
    egg_type = Column(String(30), default="amber_warmth")
    avatar_traits_summary = Column(Text, default="따뜻한 눈매와 부드러운 미소를 지닌 아기 분신")
    evolution_stage = Column(Integer, default=1)  # 1 ~ 4
    evolution_score = Column(Integer, default=0)
    total_chat_turns = Column(Integer, default=0)
    affection_score = Column(Integer, default=55)
    energy_score = Column(Integer, default=75)
    sync_score = Column(Integer, default=50)
    memory_crystals = Column(Integer, default=1)
    tone_style = Column(String(30), default="warm_informal")
    defense_pattern = Column(Text, default="")
    updated_at = Column(DateTime, default=datetime.utcnow)

    owner = relationship("UserAccount", back_populates="pet")

class MemoryImprint(Base):
    __tablename__ = "memory_imprints"
    id = Column(Integer, primary_key=True, index=True)
    pet_id = Column(Integer, ForeignKey("pet_profiles.id"))
    category = Column(String(30), default="memory")  # memory | worry_sealed | taste_media | training
    title = Column(String(120), nullable=False)
    content = Column(Text, nullable=False)
    media_url = Column(String(300), nullable=True)
    unlock_at = Column(String(30), nullable=True)
    created_at = Column(DateTime, default=datetime.utcnow)

class ChatLog(Base):
    __tablename__ = "chat_logs"
    id = Column(Integer, primary_key=True, index=True)
    pet_id = Column(Integer, ForeignKey("pet_profiles.id"))
    role = Column(String(15))  # user | assistant
    content = Column(Text)
    emotion_code = Column(String(30), nullable=True)
    created_at = Column(DateTime, default=datetime.utcnow)

def init_db():
    Base.metadata.create_all(bind=engine)
