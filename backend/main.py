from fastapi import FastAPI, Depends
from pydantic import BaseModel
from sqlalchemy.ext.asyncio import create_async_engine, AsyncSession
from sqlalchemy.orm import declarative_base, sessionmaker
from sqlalchemy import Column, String, Integer, BigInteger, text
from sqlalchemy.dialects.postgresql import JSONB
import os
from typing import List, Dict, Any

DATABASE_URL = os.getenv("DATABASE_URL", "postgresql+asyncpg://habla_user:habla_password@db:5432/habla_db")

engine = create_async_engine(DATABASE_URL, echo=True)
SessionLocal = sessionmaker(engine, class_=AsyncSession, expire_on_commit=False)
Base = declarative_base()

class LessonProgress(Base):
    __tablename__ = "lesson_progress"
    lesson_id = Column(String, primary_key=True, index=True)
    practice_turn_index = Column(Integer, default=0)
    review_turn_index = Column(Integer, default=0)
    practice_completed_count = Column(Integer, default=0)
    review_completed_count = Column(Integer, default=0)
    stars_earned = Column(Integer, default=0)
    best_xp = Column(Integer, default=0)
    next_review_epoch_day = Column(BigInteger, nullable=True)

class LessonEntity(Base):
    __tablename__ = "lessons"
    id = Column(String, primary_key=True)
    data = Column(JSONB)

class VoiceEntity(Base):
    __tablename__ = "voices"
    id = Column(String, primary_key=True)
    data = Column(JSONB)

class PhraseEntity(Base):
    __tablename__ = "phrases"
    id = Column(String, primary_key=True)
    data = Column(JSONB)

app = FastAPI(title="HablaYa Local Sync API")

@app.on_event("startup")
async def startup():
    async with engine.begin() as conn:
        await conn.run_sync(Base.metadata.create_all)

class ProgressSyncRequest(BaseModel):
    lessonId: str
    practiceTurnIndex: int
    reviewTurnIndex: int
    practiceCompletedCount: int
    reviewCompletedCount: int
    starsEarned: int
    bestXp: int
    nextReviewEpochDay: int | None = None

class CatalogSyncRequest(BaseModel):
    lessons: List[Dict[str, Any]]
    voices: List[Dict[str, Any]]
    phrases: List[Dict[str, Any]]

@app.post("/sync/progress")
async def sync_progress(req: ProgressSyncRequest):
    async with SessionLocal() as session:
        result = await session.get(LessonProgress, req.lessonId)
        if result:
            result.practice_turn_index = req.practiceTurnIndex
            result.review_turn_index = req.reviewTurnIndex
            result.practice_completed_count = req.practiceCompletedCount
            result.review_completed_count = req.reviewCompletedCount
            result.stars_earned = max(result.stars_earned, req.starsEarned)
            result.best_xp = max(result.best_xp, req.bestXp)
            result.next_review_epoch_day = req.nextReviewEpochDay
        else:
            new_prog = LessonProgress(
                lesson_id=req.lessonId,
                practice_turn_index=req.practiceTurnIndex,
                review_turn_index=req.reviewTurnIndex,
                practice_completed_count=req.practiceCompletedCount,
                review_completed_count=req.reviewCompletedCount,
                stars_earned=req.starsEarned,
                best_xp=req.bestXp,
                next_review_epoch_day=req.nextReviewEpochDay
            )
            session.add(new_prog)
        await session.commit()
    return {"status": "success", "lessonId": req.lessonId}

@app.post("/catalog/seed")
async def seed_catalog(req: CatalogSyncRequest):
    async with SessionLocal() as session:
        await session.execute(text("DELETE FROM lessons"))
        await session.execute(text("DELETE FROM voices"))
        await session.execute(text("DELETE FROM phrases"))

        for l in req.lessons:
            session.add(LessonEntity(id=l["id"], data=l))
        for v in req.voices:
            session.add(VoiceEntity(id=v["id"], data=v))
        for p in req.phrases:
            session.add(PhraseEntity(id=p["id"], data=p))

        await session.commit()
    return {"status": "seeded"}

@app.get("/catalog")
async def get_catalog():
    async with SessionLocal() as session:
        lessons_res = await session.execute(text("SELECT data FROM lessons"))
        voices_res = await session.execute(text("SELECT data FROM voices"))
        phrases_res = await session.execute(text("SELECT data FROM phrases"))

        lessons = [row[0] for row in lessons_res]
        voices = [row[0] for row in voices_res]
        phrases = [row[0] for row in phrases_res]

    return {"lessons": lessons, "voices": voices, "phrases": phrases}
