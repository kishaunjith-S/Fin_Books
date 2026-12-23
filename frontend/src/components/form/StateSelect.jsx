import { GST_STATES } from '../../constants/gstStates'
import { inputClass } from './FormField'

/** <select> of GST states. Takes the props from useRecordForm's bind('stateCode'). */
export default function StateSelect(props) {
  return (
    <select {...props} className={inputClass}>
      <option value="">Select a state</option>
      {GST_STATES.map((state) => (
        <option key={state.code} value={state.code}>
          {state.code} – {state.name}
        </option>
      ))}
    </select>
  )
}
