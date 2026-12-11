@echo off
rem Some stages of the tasks over the works run alone, whole, one after another, and the application ended then
rem (docs/computations.md, 13): run-stages.bat TEXT_FIELD_ENCODING WORK_MANNER_MAKING CONTENT_FULL_TEXT_INDEXING - the stages by their names (WorkStage), in
rem their order. The application must be stopped first: it is started here as run.bat starts it, on the card, its
rem queue admitting the works of the stage under way alone; it answers requests meanwhile. What else waits stays in the
rem queue for the next start of run.bat. A profile of the run: set RECOMMEND4ME_OPTS to the JVM's options first,
rem for instance -XX:StartFlightRecording=filename=data\stages.jfr,settings=profile
if "%~1"=="" (
  echo Name the stages: run-stages.bat TEXT_FIELD_ENCODING WORK_MANNER_MAKING CONTENT_FULL_TEXT_INDEXING
  exit /b 1
)
set STAGES=%~1
:more
shift
if "%~1"=="" goto run
set STAGES=%STAGES%,%~1
goto more
:run
call "%~dp0run.bat" gpu --recommend4me.stage-run=%STAGES%
