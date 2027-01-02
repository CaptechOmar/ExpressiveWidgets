package com.captechomar.widgets.ui.tools

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.Composable
import androidx.graphics.shapes.RoundedPolygon
import com.captechomar.widgets.R

/** One tool: a small page with its own content. */
class Tool(
    val id: String,
    val title: String,
    val description: String,
    val iconRes: Int,
    /** A tool that takes the whole screen, with its own floating controls (the ruler). */
    val fullScreen: Boolean = false,
    /** A tool that fills the space under its header instead of scrolling (the level). */
    val fill: Boolean = false,
    val content: @Composable () -> Unit,
)

/** A group of tools, shown as a coloured tile on the Tools tab. To add a category or a tool, add it to [ToolCategories]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class ToolCategory(
    val id: String,
    val title: String,
    val description: String,
    val iconRes: Int,
    val shape: RoundedPolygon,
    val tools: List<Tool>,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object ToolCategories {
    val all: List<ToolCategory> = listOf(
        ToolCategory(
            "everyday", "Everyday", "Ruler, QR codes, estimators, timer", R.drawable.cat_everyday, MaterialShapes.Arch,
            listOf(
                Tool("ruler", "Ruler", "Measure on your screen in cm or inches", R.drawable.tool_ruler, fullScreen = true) { RulerTool() },
                Tool("compass", "Compass", "Which way you are facing", R.drawable.tool_compass) { CompassTool() },
                Tool("level", "Level", "Check if a surface is flat", R.drawable.tool_level, fill = true) { LevelTool() },
                Tool("barometer", "Barometer", "Air pressure and altitude", R.drawable.tool_barometer) { BarometerTool() },
                Tool("pomodoro", "Pomodoro timer", "Focus timer with a tomato that fills up pixel by pixel as time passes, plus breaks.", R.drawable.tool_pomodoro) { PomodoroTool() },
                Tool("qr", "QR code generator", "Turn text or a link into a QR code", R.drawable.tool_qr) { QrTool() },
                Tool("recipe", "Recipe Portion Scaler", "Scale recipe ingredients for different serving sizes.", R.drawable.tool_recipe) { RecipeScaleTool() },
                Tool("paint", "Paint Estimator", "Calculate how much paint you need for your walls.", R.drawable.tool_paint) { PaintTool() },
                Tool("tile", "Tile/Flooring Estimator", "Calculate tiles or flooring pieces needed for your room.", R.drawable.tool_tile) { TileTool() },
                Tool("fuel", "Fuel Cost Trip", "Calculate fuel needed and cost for your trip.", R.drawable.tool_fuel) { FuelTool() },
            ),
        ),
        ToolCategory(
            "health", "Health", "BMI, BMR, heart rate, water, sleep", R.drawable.cat_health, MaterialShapes.Ghostish,
            listOf(
                Tool("bmi", "BMI and ideal weight", "Body mass index and a healthy weight for your height", R.drawable.tool_bmi) { BmiTool() },
                Tool("water", "Water intake", "How much to drink in a day", R.drawable.tool_water) { WaterTool() },
                Tool("sleep", "Sleep calculator", "When to go to bed or wake up", R.drawable.tool_sleep) { SleepTool() },
                Tool("breathing", "Breathing exercise", "Breathe in and out with two moving shapes", R.drawable.tool_breathing, fill = true) { BreathingTool() },
                Tool("bmr", "BMR", "Calories your body burns at rest", R.drawable.tool_bmr) { BmrTool() },
                Tool("heart", "Target heart rate", "Max heart rate and training zones", R.drawable.tool_heart) { HeartRateTool() },
            ),
        ),
        ToolCategory(
            "finance", "Finance", "Tips, loans, salary, investing", R.drawable.cat_finance, MaterialShapes.Slanted,
            listOf(
                Tool("tip", "Tip and split", "Tip a bill and share it", R.drawable.tool_tip) { TipTool() },
                Tool("loan", "Loan payment", "Monthly payment and total interest", R.drawable.tool_loan) { LoanTool() },
                Tool("discount", "Discount", "The price after a sale", R.drawable.tool_discount) { DiscountTool() },
                Tool("salary", "Salary to hourly", "Annual or monthly pay as an hourly rate", R.drawable.tool_salary) { SalaryTool() },
                Tool("invest", "Investment growth", "See how savings grow over time", R.drawable.tool_invest) { InvestmentTool() },
            ),
        ),
        ToolCategory(
            "calculation", "Calculation", "Age, dates, time zones", R.drawable.cat_calculation, MaterialShapes.Bun,
            listOf(
                Tool("age", "Age calculator", "Your exact age and next birthday", R.drawable.tool_age) { AgeTool() },
                Tool("until", "Days until", "Count the days to a date", R.drawable.tool_days_until) { DaysUntilTool() },
                Tool("between", "Date difference", "Time between two dates", R.drawable.tool_date_diff) { DateDifferenceTool() },
                Tool("counter", "Counter", "Count up and down from any number", R.drawable.tool_counter) { CounterTool() },
                Tool("zone", "Time zones", "Pick a country to see its time zone", R.drawable.tool_timezone) { TimeZoneTool() },
            ),
        ),
        ToolCategory(
            "random", "Randomizer", "Dice, coin, wheel, games", R.drawable.cat_random, MaterialShapes.Cookie6Sided,
            listOf(
                Tool("dice", "Dice", "Roll one to four dice", R.drawable.tool_dice) { DiceTool() },
                Tool("coin", "Coin flip", "Heads or tails", R.drawable.tool_coin) { CoinTool() },
                Tool("number", "Random number", "Pick a number in a range", R.drawable.tool_number) { NumberTool() },
                Tool("picker", "Pick from a list", "Let the app choose for you", R.drawable.tool_picker) { PickerTool() },
                Tool("wheel", "Lucky wheel", "Spin a wheel of your own options", R.drawable.tool_wheel) { LuckyWheelTool() },
                Tool("bottle", "Spin the bottle", "Spin and see who it points at", R.drawable.tool_bottle) { SpinBottleTool() },
                Tool("rps", "Rock paper scissors", "Play against the phone", R.drawable.tool_rps) { RockPaperScissorsTool() },
            ),
        ),
    )
}
