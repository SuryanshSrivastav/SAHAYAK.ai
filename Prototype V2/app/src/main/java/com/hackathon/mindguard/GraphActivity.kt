package com.hackathon.mindguard

import android.graphics.Color
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.ValueFormatter

class GraphActivity : AppCompatActivity() {

    private lateinit var stressTrendChart: LineChart

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_graph)

        stressTrendChart = findViewById(R.id.chart_stress_trend)
        setupStressTrendChart()
        renderStressTrend()
    }

    override fun onResume() {
        super.onResume()
        renderStressTrend()
    }

    private fun setupStressTrendChart() {
        stressTrendChart.apply {
            description.isEnabled = false
            legend.isEnabled = false
            setTouchEnabled(false)
            setScaleEnabled(false)
            axisRight.isEnabled = false
            setNoDataText("Tap Analyze Now to start trend")
            setNoDataTextColor(Color.parseColor("#7A7A7A"))
            setExtraOffsets(8f, 8f, 8f, 8f)

            axisLeft.apply {
                axisMinimum = 0f
                axisMaximum = 100f
                granularity = 20f
                textColor = Color.parseColor("#7A7A7A")
                gridColor = Color.parseColor("#E9EBE8")
            }

            xAxis.apply {
                position = XAxis.XAxisPosition.BOTTOM
                granularity = 1f
                setDrawGridLines(false)
                textColor = Color.parseColor("#7A7A7A")
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String {
                        return value.toInt().toString()
                    }
                }
            }
        }
    }

    private fun renderStressTrend() {
        val entries = AppState.stressHistory.mapIndexed { index, score ->
            Entry((index + 1).toFloat(), score.toFloat())
        }

        val dataSet = LineDataSet(entries, "Stress").apply {
            color = Color.parseColor("#6FAF85")
            lineWidth = 2.5f
            setDrawCircles(true)
            circleRadius = 3.5f
            setCircleColor(Color.parseColor("#6FAF85"))
            setDrawValues(false)
            mode = LineDataSet.Mode.CUBIC_BEZIER
            setDrawFilled(true)
            fillColor = Color.parseColor("#A5D6A7")
            fillAlpha = 90
            highLightColor = Color.parseColor("#FFD54F")
        }

        stressTrendChart.xAxis.axisMinimum = 1f
        stressTrendChart.xAxis.axisMaximum = AppState.stressHistory.size.coerceAtLeast(1).toFloat()
        stressTrendChart.data = LineData(dataSet)
        stressTrendChart.animateX(250)
        stressTrendChart.invalidate()
    }
}
